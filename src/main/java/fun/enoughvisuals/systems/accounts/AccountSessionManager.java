package fun.enoughvisuals.systems.accounts;

import fun.enoughvisuals.mixins.accessors.MinecraftClientAccessor;
import fun.enoughvisuals.systems.network.RemoteConfig;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.multiplayer.ProfileKeyPairManager;

public final class AccountSessionManager {
    private static User originalSession;
    private static ProfileKeyPairManager originalProfileKeys;

    private AccountSessionManager() {
    }

    public static void switchTo(AccountProfile profile) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || profile == null) return;

        captureOriginal(client);
        if (isOriginal(profile)) {
            apply(client, originalSession, originalProfileKeys);
            AccountRepository.saveSelected(profile.name());
            return;
        }

        User session = new User(
                profile.name(),
                profile.uuid(),
                "",
                Optional.empty(),
                Optional.empty(),
                User.Type.LEGACY
        );
        apply(client, session, ProfileKeyPairManager.EMPTY_KEY_MANAGER);
        AccountRepository.saveSelected(profile.name());
    }

    public static void restoreLastSelected() {
        String selectedName = AccountRepository.selectedName();
        if (selectedName.isBlank()) return;

        List<AccountProfile> accounts = AccountRepository.load();
        for (AccountProfile account : accounts) {
            if (account.name().equalsIgnoreCase(selectedName)) {
                switchTo(account);
                return;
            }
        }
        AccountRepository.saveSelected(null);
    }

    public static UUID offlineUuid(String name) {
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
    }

    private static void captureOriginal(Minecraft client) {
        if (originalSession != null) return;
        originalSession = client.getUser();
        originalProfileKeys = client.getProfileKeyPairManager();
    }

    private static boolean isOriginal(AccountProfile profile) {
        return originalSession != null
                && originalSession.getName().equalsIgnoreCase(profile.name())
                && originalSession.getProfileId() != null
                && originalSession.getProfileId().equals(profile.uuid());
    }

    private static void apply(Minecraft client, User session, ProfileKeyPairManager profileKeys) {
        MinecraftClientAccessor accessor = (MinecraftClientAccessor) client;
        accessor.enough$setSession(session);
        accessor.enough$setProfileKeys(profileKeys == null ? ProfileKeyPairManager.EMPTY_KEY_MANAGER : profileKeys);
        RemoteConfig.getInstance().requestImmediateSync();
    }
}
