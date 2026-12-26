package com.deyxzazz.develite.end.entity;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

public final class ModEntities {
    public static final ResourceKey<EntityType<?>> STALKER_KEY = ResourceKey.create(
            Registries.ENTITY_TYPE,
            Identifier.fromNamespaceAndPath("develite-end", "stalker")
    );

    public static final EntityType<StalkerEntity> STALKER = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            STALKER_KEY,
            EntityType.Builder.of(StalkerEntity::new, MobCategory.MONSTER)
                    .sized(0.6f, 1.8f)
                    .build(STALKER_KEY)
    );

    private ModEntities() {
    }

    public static void register() {
        FabricDefaultAttributeRegistry.register(STALKER, StalkerEntity.createAttributes());
    }
}