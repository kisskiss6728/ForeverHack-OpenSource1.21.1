package nacho;

import net.fabricmc.api.ModInitializer;

public final class Forever implements ModInitializer {
    @Override
    public void onInitialize() {
        dev.kissoo.Forever.initialize();
    }
}
