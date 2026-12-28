package fun.enoughvisuals.systems.graffiti;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import fun.enoughvisuals.systems.modules.modules.client.Graffiti;
import fun.enoughvisuals.systems.network.RemoteConfig;
import fun.enoughvisuals.ui.clickgui.MenuScreen;
import fun.enoughvisuals.ui.screen.GraffitiWheelScreen;
import fun.enoughvisuals.utils.font.CustomFontRenderer;
import fun.enoughvisuals.utils.font.CustomFontRenderer.FontWeight;
import fun.enoughvisuals.utils.render.GuiRenderUtil26;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;

/** Graffiti wheel, raycast placement, sync state and batched world rendering. */
public final class GraffitiManager {
    private static final GraffitiManager INSTANCE = new GraffitiManager();
    private static final int PAGE_SIZE = 8;
    private static final int LOCAL_LIMIT = 25;
    private static final long TTL_MS = 30L * 60L * 1000L;
    private static final long PLACE_COOLDOWN_MS = 5_000L;
    private static final double MAX_PLACE_DISTANCE = 6.0;
    private static final double MAX_RENDER_DISTANCE_SQ = 96.0 * 96.0;
    private static final float INNER_RADIUS = 48f;
    private static final float OUTER_RADIUS = 108f;
    private static final float GAP_DEGREES = 3.2f;
    private static final float DECAL_HALF_SIZE = 0.5f;
    private static final float SURFACE_OFFSET = 0.0035f;

    private final Minecraft mc = Minecraft.getInstance();
    private final List<GraffitiCatalog.Entry> catalog = GraffitiCatalog.entries();
    private final Map<String, Placement> placements = new ConcurrentHashMap<>();
    private final ConcurrentLinkedDeque<PendingAction> pendingActions = new ConcurrentLinkedDeque<>();
    private final float[] slotHover = new float[PAGE_SIZE];

    private boolean open;
    private float animation;
    private long lastFrame;
    private double cursorX;
    private double cursorY;
    private int page;
    private int hoveredSlot = -1;
    private long nextPlacementAtMs;

    private GraffitiManager() {
    }

    public static GraffitiManager getInstance() {
        return INSTANCE;
    }

    public boolean onKey(int key, int action) {
        Graffiti module = Graffiti.getInstance();
        if (module == null || !module.isEnabled()) return false;
        if (key == module.quickKey() && action == InputConstants.PRESS
                && key != module.wheelKey() && mc.player != null && mc.level != null && mc.screen == null) {
            GraffitiCatalog.Entry last = GraffitiCatalog.find(module.lastAsset());
            if (last == null) return false;
            place(last);
            return true;
        }
        if (key != module.wheelKey()) return false;
        if (action == InputConstants.PRESS && mc.player != null && mc.level != null && mc.screen == null) {
            open = true;
            page = 0;
            hoveredSlot = -1;
            cursorX = cursorY = 0.0;
            lastFrame = System.currentTimeMillis();
            mc.gui.setScreen(new GraffitiWheelScreen());
            return true;
        }
        if (action == 0 && open) {
            updateHovered();
            GraffitiCatalog.Entry selected = selectedEntry();
            open = false;
            hoveredSlot = -1;
            if (mc.screen instanceof GraffitiWheelScreen) mc.gui.setScreen(null);
            if (selected != null) place(selected);
            return true;
        }
        return open;
    }

    public void cancelWheel() {
        open = false;
        hoveredSlot = -1;
        if (mc.screen instanceof GraffitiWheelScreen) mc.gui.setScreen(null);
    }

    public void tick() {
        if (mc.level == null || mc.player == null) {
            cancelWheel();
            placements.clear();
            pendingActions.clear();
            return;
        }
        if (open && mc.screen != null && !(mc.screen instanceof GraffitiWheelScreen)) {
            cancelWheel();
        }
        long now = System.currentTimeMillis();
        placements.entrySet().removeIf(entry -> entry.getValue().expiresAt <= now);
    }

    public void clearWorld() {
        cancelWheel();
        placements.clear();
        pendingActions.clear();
    }

    public void updatePointer(double mouseX, double mouseY, int width, int height) {
        if (!open) return;
        cursorX = mouseX - width * 0.5;
        cursorY = mouseY - height * 0.5;
        updateHovered();
    }

    public boolean scrollPage(double amount) {
        if (!open || amount == 0.0 || pageCount() <= 1) return false;
        page = Math.floorMod(page + (amount > 0 ? -1 : 1), pageCount());
        hoveredSlot = -1;
        updateHovered();
        return true;
    }

    private void place(GraffitiCatalog.Entry entry) {
        if (mc.player == null || mc.level == null) return;
        HitResult result = mc.player.pick(MAX_PLACE_DISTANCE, 1f, false);
        if (!(result instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;

        long now = System.currentTimeMillis();
        if (now < nextPlacementAtMs) return;
        Direction side = hit.getDirection();
        net.minecraft.core.BlockPos blockPos = hit.getBlockPos();
        Vec3 center = Vec3.atCenterOf(blockPos).add(Vec3.atLowerCornerOf(side.getUnitVec3i()).scale(0.5));
        float rotation = side.getAxis() == Direction.Axis.Y
                ? (float) (Math.round(Mth.wrapDegrees(mc.player.getYRot()) / 90f) * 90f)
                : 0f;
        if (overlapsExisting(center, side, rotation)) return;
        nextPlacementAtMs = now + PLACE_COOLDOWN_MS;
        String id = UUID.randomUUID().toString();
        Placement placement = new Placement(id, mc.player.getUUID().toString(), entry.id(), dimensionId(),
                center, side, rotation, now, now + TTL_MS);
        placements.put(id, placement);
        enforceLocalLimit(mc.player.getUUID().toString());
        pendingActions.addLast(PendingAction.place(placement));
        RemoteConfig.getInstance().requestImmediateRealtimeSync();
        Graffiti module = Graffiti.getInstance();
        if (module != null) module.rememberAsset(entry.id());
    }

    private void enforceLocalLimit(String owner) {
        List<Placement> owned = placements.values().stream()
                .filter(value -> value.owner.equalsIgnoreCase(owner))
                .sorted(Comparator.comparingLong(value -> value.createdAt))
                .toList();
        for (int i = 0; i < owned.size() - LOCAL_LIMIT; i++) placements.remove(owned.get(i).id);
    }

    /** Deletes the nearest owned decal under the crosshair and consumes that attack click. */
    public boolean deleteLookedAtOwn() {
        Graffiti module = Graffiti.getInstance();
        if (module == null || !module.isEnabled() || mc.player == null || mc.level == null
                || mc.screen != null) return false;
        String owner = mc.player.getUUID().toString();
        Vec3 origin = mc.player.getEyePosition();
        Vec3 direction = mc.player.getViewVector(1f).normalize();
        HitResult blockHit = mc.player.pick(MAX_PLACE_DISTANCE, 1f, false);
        double blockDistance = blockHit.getType() == HitResult.Type.MISS
                ? MAX_PLACE_DISTANCE + 1.0 : blockHit.getLocation().distanceTo(origin);

        Placement nearest = null;
        double nearestDistance = Double.POSITIVE_INFINITY;
        for (Placement placement : placements.values()) {
            if (!placement.owner.equalsIgnoreCase(owner) || !placement.dimension.equals(dimensionId())) continue;
            Basis basis = basis(placement.side, placement.rotation);
            Vec3 center = placement.position.add(basis.normal.scale(SURFACE_OFFSET));
            double denominator = direction.dot(basis.normal);
            if (Math.abs(denominator) < 1.0e-6) continue;
            double distance = center.subtract(origin).dot(basis.normal) / denominator;
            if (distance < 0.0 || distance > MAX_PLACE_DISTANCE || distance > blockDistance + 0.08
                    || distance >= nearestDistance) continue;
            Vec3 offset = origin.add(direction.scale(distance)).subtract(center);
            if (Math.abs(offset.dot(basis.right)) <= DECAL_HALF_SIZE + 0.02
                    && Math.abs(offset.dot(basis.up)) <= DECAL_HALF_SIZE + 0.02) {
                nearest = placement;
                nearestDistance = distance;
            }
        }
        if (nearest == null) return false;
        placements.remove(nearest.id);
        pendingActions.addLast(PendingAction.delete(nearest.id));
        RemoteConfig.getInstance().requestImmediateRealtimeSync();
        return true;
    }

    private boolean overlapsExisting(Vec3 position, Direction side, float rotation) {
        String dimension = dimensionId();
        for (Placement placement : placements.values()) {
            if (placement.dimension.equals(dimension)
                    && overlaps(position, side, rotation, placement.position, placement.side, placement.rotation)) {
                return true;
            }
        }
        return false;
    }

    static boolean overlaps(Vec3 firstPosition, Direction firstSide, float firstRotation,
                            Vec3 secondPosition, Direction secondSide, float secondRotation) {
        if (firstSide != secondSide) return false;
        return firstPosition.distanceToSqr(secondPosition) < 0.25;
    }

    public void appendSync(JsonObject request) {
        if (mc.player == null || mc.getCurrentServer() == null) return;
        request.addProperty("game_server", mc.getCurrentServer().ip);
        PendingAction current = pendingActions.peekFirst();
        if (current == null) return;
        JsonObject action = new JsonObject();
        action.addProperty("op", current.type == ActionType.DELETE ? "delete" : "place");
        action.addProperty("id", current.id);
        if (current.placement != null) {
            Placement placement = current.placement;
            action.addProperty("asset", placement.asset);
            action.addProperty("dimension", placement.dimension);
            action.addProperty("x", placement.position.x);
            action.addProperty("y", placement.position.y);
            action.addProperty("z", placement.position.z);
            action.addProperty("side", placement.side.get3DDataValue());
            action.addProperty("rotation", placement.rotation);
        }
        request.add("graffiti_action", action);
    }

    public void applySync(JsonObject response) {
        if (mc.player == null || mc.level == null || mc.getCurrentServer() == null) return;
        String ack = string(response, "graffiti_ack");
        PendingAction currentPending = pendingActions.peekFirst();
        if (currentPending != null && currentPending.id.equals(ack)) {
            pendingActions.pollFirst();
        }

        JsonArray array = response.has("active_graffiti") && response.get("active_graffiti").isJsonArray()
                ? response.getAsJsonArray("active_graffiti") : new JsonArray();
        Map<String, Placement> received = new LinkedHashMap<>();
        for (JsonElement element : array) {
            try {
                JsonObject item = element.getAsJsonObject();
                String asset = item.get("asset").getAsString();
                if (GraffitiCatalog.find(asset) == null) continue;
                Direction side = Direction.from3DDataValue(item.get("side").getAsInt());
                Placement placement = new Placement(
                        item.get("id").getAsString(), item.get("uuid").getAsString(), asset,
                        item.get("dimension").getAsString(),
                        new Vec3(item.get("x").getAsDouble(), item.get("y").getAsDouble(), item.get("z").getAsDouble()),
                        side, item.get("rotation").getAsFloat(),
                        item.get("created_at_ms").getAsLong(), item.get("expires_at_ms").getAsLong());
                received.put(placement.id, placement);
            } catch (RuntimeException ignored) {
            }
        }

        for (PendingAction action : pendingActions) {
            if (action.type == ActionType.PLACE && action.placement != null) {
                received.putIfAbsent(action.id, action.placement);
            } else if (action.type == ActionType.DELETE) {
                received.remove(action.id);
            }
        }
        placements.clear();
        placements.putAll(received);
    }

    public void renderWheel(GuiGraphicsExtractor context) {
        long now = System.currentTimeMillis();
        float dt = lastFrame == 0 ? 1f / 60f : Mth.clamp((now - lastFrame) / 1000f, 0.001f, 0.05f);
        lastFrame = now;
        animation = approach(animation, open ? 1f : 0f, dt, 12f);
        if (animation <= 0.001f && !open) return;
        updateHovered();
        for (int i = 0; i < PAGE_SIZE; i++) slotHover[i] = approach(slotHover[i], hoveredSlot == i ? 1f : 0f, dt, 16f);

        float alpha = easeOutCubic(Mth.clamp(animation, 0f, 1f));
        float cx = context.guiWidth() * 0.5f;
        float cy = context.guiHeight() * 0.5f;
        float scale = 0.82f + 0.18f * alpha;
        float inner = INNER_RADIUS * scale;
        float outer = OUTER_RADIUS * scale;
        context.fill(0, 0, context.guiWidth(), context.guiHeight(), withAlpha(0xFF000000, 0.30f * alpha));

        for (int slot = 0; slot < PAGE_SIZE; slot++) {
            float hover = slotHover[slot];
            float start = -90f + slot * 45f + GAP_DEGREES * 0.5f;
            float end = -90f + (slot + 1) * 45f - GAP_DEGREES * 0.5f;
            float pieceAlpha = 0.90f + (0.80f - 0.90f) * hover;
            GuiRenderUtil26.drawRingSector(context, cx, cy, inner, outer + hover * 3f,
                    start, end, withAlpha(0xFF121214, pieceAlpha * alpha));
        }
        GuiRenderUtil26.drawCircle(context, cx, cy, Math.max(1f, inner - 3f),
                withAlpha(0xFF121214, 0.90f * alpha));

        for (int slot = 0; slot < PAGE_SIZE; slot++) {
            int index = page * PAGE_SIZE + slot;
            if (index >= catalog.size()) continue;
            GraffitiCatalog.Entry entry = catalog.get(index);
            float angle = (float) Math.toRadians(-67.5f + slot * 45f);
            float radius = (inner + outer) * 0.5f + slotHover[slot] * 1.5f;
            float x = cx + (float) Math.cos(angle) * radius;
            float y = cy + (float) Math.sin(angle) * radius;
            drawThumbnail(context, entry, x - 16f, y - 20f, 32f, alpha);
            CustomFontRenderer.drawCenteredText(context, compact(entry.title()), x, y + 16f,
                    4.5f, withAlpha(0xFFE1E1E5, alpha), FontWeight.SEMIBOLD);
        }

        GraffitiCatalog.Entry selected = selectedEntry();
        CustomFontRenderer.drawCenteredText(context, selected == null ? "Граффити" : selected.title(), cx, cy - 6f,
                selected != null && selected.title().length() > 14 ? 4.9f : 6.4f,
                withAlpha(0xFFFFFFFF, alpha), FontWeight.SEMIBOLD);
        CustomFontRenderer.drawCenteredText(context, (page + 1) + " / " + pageCount(), cx, cy + 7f,
                4.8f, withAlpha(0xFF8D8D96, alpha), FontWeight.SEMIBOLD);
        float dotsY = cy + outer + 15f;
        for (int i = 0; i < pageCount(); i++) {
            float x = cx + (i - (pageCount() - 1) * 0.5f) * 8f;
            GuiRenderUtil26.drawCircle(context, x, dotsY, i == page ? 2.2f : 1.5f,
                    withAlpha(i == page ? MenuScreen.ACCENT_LIGHT : 0xFF74747B, alpha));
        }
        GuiRenderUtil26.drawCircle(context, cx + (float) cursorX, cy + (float) cursorY, 3.1f,
                withAlpha(0xFFFFFFFF, alpha));
    }

    private static void drawThumbnail(GuiGraphicsExtractor context, GraffitiCatalog.Entry entry,
                                      float x, float y, float size, float alpha) {
        int cell = entry.animated() ? 128 : 256;
        int atlasWidth = entry.columns() * cell;
        int atlasHeight = entry.rows() * cell;
        int frame = entry.frame(System.currentTimeMillis());
        int sourceX = (frame % entry.columns()) * cell;
        int sourceY = (frame / entry.columns()) * cell;
        int tint = (Math.max(0, Math.min(255, Math.round(alpha * 255f))) << 24) | 0x00FFFFFF;
        context.blit(RenderPipelines.GUI_TEXTURED, entry.texture(),
                Math.round(x), Math.round(y), sourceX, sourceY,
                Math.round(size), Math.round(size), cell, cell, atlasWidth, atlasHeight, tint);
    }

    public void renderWorld(LevelRenderContext context) {
        Graffiti module = Graffiti.getInstance();
        if (mc.level == null || context == null || placements.isEmpty()) return;
        boolean localEnabled = module != null && module.isEnabled();
        String localUuid = mc.player == null ? "" : mc.player.getStringUUID();
        String dimension = dimensionId();
        Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
        long now = System.currentTimeMillis();
        Map<Identifier, RenderBatch> batches = new HashMap<>();

        for (Placement placement : placements.values()) {
            if (!localEnabled && placement.owner.equalsIgnoreCase(localUuid)) continue;
            if (!placement.dimension.equals(dimension) || placement.expiresAt <= now
                    || placement.position.distanceToSqr(camera) > MAX_RENDER_DISTANCE_SQ) continue;
            GraffitiCatalog.Entry entry = GraffitiCatalog.find(placement.asset);
            if (entry == null) continue;
            batches.computeIfAbsent(entry.texture(), ignored -> new RenderBatch(entry))
                    .placements.add(placement);
        }
        if (batches.isEmpty()) return;

        SubmitNodeCollector collector = context.submitNodeCollector();
        for (RenderBatch batch : batches.values()) {
            List<GraffitiVertex> vertices = new ArrayList<>(batch.placements.size() * 4);
            for (Placement placement : batch.placements) {
                appendQuad(vertices, camera, placement, batch.entry, now);
            }
            if (vertices.isEmpty()) continue;

            RenderType renderType = RenderTypes.entityTranslucent(batch.entry.texture(), false);
            collector.submitCustomGeometry(context.poseStack(), renderType, (pose, consumer) -> {
                Matrix4f matrix = pose.pose();
                for (GraffitiVertex vertex : vertices) {
                    consumer.addVertex(matrix, vertex.x, vertex.y, vertex.z)
                            .setColor(255, 255, 255, 255)
                            .setUv(vertex.u, vertex.v)
                            .setOverlay(OverlayTexture.NO_OVERLAY)
                            .setLight(15728880)
                            .setNormal(vertex.normalX, vertex.normalY, vertex.normalZ);
                }
            });
        }
    }

    private static void appendQuad(List<GraffitiVertex> vertices, Vec3 camera,
                                   Placement placement, GraffitiCatalog.Entry entry, long now) {
        Basis basis = basis(placement.side, placement.rotation);
        Vec3 center = placement.position.add(basis.normal.scale(SURFACE_OFFSET)).subtract(camera);
        Vec3 right = basis.right.scale(DECAL_HALF_SIZE);
        Vec3 up = basis.up.scale(DECAL_HALF_SIZE);
        Vec3 a = center.subtract(right).add(up);
        Vec3 b = center.subtract(right).subtract(up);
        Vec3 c = center.add(right).subtract(up);
        Vec3 d = center.add(right).add(up);
        int frame = entry.frame(Math.max(0L, now - placement.createdAt));
        float u0 = entry.u(frame);
        float v0 = entry.v(frame);
        float u1 = u0 + entry.uSize();
        float v1 = v0 + entry.vSize();
        float nx = (float) basis.normal.x;
        float ny = (float) basis.normal.y;
        float nz = (float) basis.normal.z;
        vertices.add(new GraffitiVertex((float) a.x, (float) a.y, (float) a.z, u0, v0, nx, ny, nz));
        vertices.add(new GraffitiVertex((float) b.x, (float) b.y, (float) b.z, u0, v1, nx, ny, nz));
        vertices.add(new GraffitiVertex((float) c.x, (float) c.y, (float) c.z, u1, v1, nx, ny, nz));
        vertices.add(new GraffitiVertex((float) d.x, (float) d.y, (float) d.z, u1, v0, nx, ny, nz));
    }

    private static void appendQuad(BufferBuilder buffer, Matrix4f matrix, Vec3 camera,
                                   Placement placement, GraffitiCatalog.Entry entry, long now) {
        Basis basis = basis(placement.side, placement.rotation);
        Vec3 center = placement.position.add(basis.normal.scale(SURFACE_OFFSET)).subtract(camera);
        Vec3 right = basis.right.scale(DECAL_HALF_SIZE);
        Vec3 up = basis.up.scale(DECAL_HALF_SIZE);
        Vec3 a = center.subtract(right).add(up);
        Vec3 b = center.subtract(right).subtract(up);
        Vec3 c = center.add(right).subtract(up);
        Vec3 d = center.add(right).add(up);
        int frame = entry.frame(Math.max(0L, now - placement.createdAt));
        float u0 = entry.u(frame);
        float v0 = entry.v(frame);
        float u1 = u0 + entry.uSize();
        float v1 = v0 + entry.vSize();
        vertex(buffer, matrix, a, u0, v0);
        vertex(buffer, matrix, b, u0, v1);
        vertex(buffer, matrix, c, u1, v1);
        vertex(buffer, matrix, d, u1, v0);
    }

    static Basis basis(Direction side, float rotation) {
        Vec3i vector = side.getUnitVec3i();
        Vec3 normal = new Vec3(vector.getX(), vector.getY(), vector.getZ());
        Vec3 up;
        if (side.getAxis() == Direction.Axis.Y) {
            double radians = Math.toRadians(rotation);
            up = new Vec3(-Math.sin(radians), 0.0, Math.cos(radians)).normalize();
        } else {
            up = new Vec3(0.0, 1.0, 0.0);
        }
        Vec3 right = up.cross(normal).normalize();
        return new Basis(right, up, normal);
    }

    private void updateHovered() {
        int slot = -1;
        double distance = Math.hypot(cursorX, cursorY);
        if (distance >= INNER_RADIUS && distance <= OUTER_RADIUS + 7.0) {
            double degrees = Math.toDegrees(Math.atan2(cursorY, cursorX));
            double normalized = (degrees + 90.0 + 360.0) % 360.0;
            int candidate = Math.min(PAGE_SIZE - 1, (int) (normalized / 45.0));
            double within = normalized - candidate * 45.0;
            if (within >= GAP_DEGREES * 0.5 && within <= 45.0 - GAP_DEGREES * 0.5
                    && page * PAGE_SIZE + candidate < catalog.size()) slot = candidate;
        }
        hoveredSlot = slot;
    }

    private GraffitiCatalog.Entry selectedEntry() {
        int index = hoveredSlot < 0 ? -1 : page * PAGE_SIZE + hoveredSlot;
        return index >= 0 && index < catalog.size() ? catalog.get(index) : null;
    }

    private int pageCount() {
        return Math.max(1, (catalog.size() + PAGE_SIZE - 1) / PAGE_SIZE);
    }

    private String dimensionId() {
        return mc.level == null ? "" : mc.level.dimension().location().toString();
    }

    private static String string(JsonObject object, String key) {
        try {
            return object.has(key) && !object.get(key).isJsonNull() ? object.get(key).getAsString() : "";
        } catch (RuntimeException ignored) {
            return "";
        }
    }

    private static String compact(String value) {
        if (value.length() <= 15) return value;
        return value.substring(0, 13) + "…";
    }

    private static float approach(float current, float target, float dt, float speed) {
        return current + (target - current) * (1f - (float) Math.exp(-speed * dt));
    }

    private static float easeOutCubic(float value) {
        float inverse = 1f - value;
        return 1f - inverse * inverse * inverse;
    }

    private static int withAlpha(int color, float alpha) {
        return (Mth.clamp((int) ((color >>> 24) * alpha), 0, 255) << 24) | (color & 0x00FFFFFF);
    }

    record Basis(Vec3 right, Vec3 up, Vec3 normal) {
    }

    private enum ActionType {
        PLACE,
        DELETE
    }

    private record PendingAction(ActionType type, String id, Placement placement) {
        private static PendingAction place(Placement placement) {
            return new PendingAction(ActionType.PLACE, placement.id, placement);
        }

        private static PendingAction delete(String id) {
            return new PendingAction(ActionType.DELETE, id, null);
        }
    }

    private record Placement(String id, String owner, String asset, String dimension, Vec3 position,
                             Direction side, float rotation, long createdAt, long expiresAt) {
    }

    private record GraffitiVertex(float x, float y, float z, float u, float v,
                                   float normalX, float normalY, float normalZ) {
    }

    private static final class RenderBatch {
        final GraffitiCatalog.Entry entry;
        final List<Placement> placements = new ArrayList<>();

        private RenderBatch(GraffitiCatalog.Entry entry) {
            this.entry = entry;
        }
    }
}
