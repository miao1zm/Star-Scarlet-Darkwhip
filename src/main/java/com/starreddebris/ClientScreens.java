package com.starreddebris;

import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** 客户端专用：注册铸造台的界面。26.3 里 MenuScreens.register 是 private，必须走这个事件。 */
public final class ClientScreens {
    private ClientScreens() {
    }

    public static void onRegisterScreens(RegisterMenuScreensEvent event) {
        event.register(StarRedDebris.CASTING_TABLE_MENU.get(), CastingTableScreen::new);
    }
}