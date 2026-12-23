package com.toolsaver;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class ConfigScreen extends Screen {
    private final Screen parent;

    public ConfigScreen(Screen parent) {
        super(Component.literal("Tool Saver"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(label(), button -> {
            ToolSaver.setEnabled(!ToolSaver.enabled);
            button.setMessage(label());
        }).pos(width / 2 - 100, height / 2 - 24).size(200, 20).build());

        addRenderableWidget(Button.builder(Component.literal("تم"), button -> onClose())
                .pos(width / 2 - 100, height / 2 + 4).size(200, 20).build());
    }

    private static Component label() {
        return Component.literal(ToolSaver.enabled ? "المود: شغال" : "المود: طافي");
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}
