package com.theemeraldpig.skyblock;

import java.util.Map;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Shapes and movement of the dungeon monsters. Box positions on the pictures must match tools/art.py. */
final class DungeonModels {
    private DungeonModels() {}

    static void init() {
        BlockRenderLayerMap.INSTANCE.putBlock(DungeonBlocks.SPIKES, RenderType.cutout());
        BlockRenderLayerMap.INSTANCE.putBlock(DungeonBlocks.SEAL, RenderType.translucent());
        DungeonBlocks.PLANTS.keySet().forEach(n -> BlockRenderLayerMap.INSTANCE.putBlock(DungeonBlocks.DECOR.get(n), RenderType.cutout()));
        BlockRenderLayerMap.INSTANCE.putBlock(DungeonBlocks.DECOR.get("sky_leaves"), RenderType.cutoutMipped());
        for (DungeonMob.Kind k : DungeonMob.Kind.values()) {
            ModelLayerLocation layer = new ModelLayerLocation(DungeonBlocks.id("dungeon_" + name(k)), "main");
            EntityModelLayerRegistry.registerModelLayer(layer, () -> shape(k));
            EntityRendererRegistry.register(DungeonBlocks.MOBS.get(k), context -> new Renderer(context, layer, k));
        }
    }

    private static String name(DungeonMob.Kind k) {
        return k.name().toLowerCase(java.util.Locale.ROOT);
    }

    private static CubeListBuilder box(int u, int v, float x, float y, float z, float w, float h, float d) {
        return CubeListBuilder.create().texOffs(u, v).addBox(x, y, z, w, h, d);
    }

    private static LayerDefinition shape(DungeonMob.Kind k) {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        switch (k) {
            case BRUTE, BOSS -> {
                PartDefinition head = root.addOrReplaceChild("head", box(0, 0, -4, -8, -4, 8, 8, 8), PartPose.offset(0, 2, -1));
                head.addOrReplaceChild("horn_right", box(32, 0, -1, -5, -1, 2, 5, 2), PartPose.offsetAndRotation(-3.5f, -6, 0, 0, 0, -0.5f));
                head.addOrReplaceChild("horn_left", box(32, 0, -1, -5, -1, 2, 5, 2).mirror(), PartPose.offsetAndRotation(3.5f, -6, 0, 0, 0, 0.5f));
                PartDefinition body = root.addOrReplaceChild("body", box(0, 16, -6, 0, -3.5f, 12, 12, 7), PartPose.offset(0, 2, 0));
                PartDefinition right = root.addOrReplaceChild("right_arm", box(38, 16, -5, -2, -2.5f, 5, 14, 5), PartPose.offset(-6, 4, 0));
                right.addOrReplaceChild("shoulder", box(20, 36, -5.5f, -3, -3, 6, 3, 6), PartPose.ZERO);
                right.addOrReplaceChild("club", box(44, 36, -1.5f, -14, -1.5f, 3, 14, 3), PartPose.offsetAndRotation(-2.5f, 11, -1, 1.4f, 0, 0));
                PartDefinition left = root.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(38, 16).mirror().addBox(0, -2, -2.5f, 5, 14, 5), PartPose.offset(6, 4, 0));
                left.addOrReplaceChild("shoulder", box(20, 36, -0.5f, -3, -3, 6, 3, 6), PartPose.ZERO);
                root.addOrReplaceChild("right_leg", box(0, 36, -2.5f, 0, -2.5f, 5, 10, 5), PartPose.offset(-3, 14, 0));
                root.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(0, 36).mirror().addBox(-2.5f, 0, -2.5f, 5, 10, 5), PartPose.offset(3, 14, 0));
                if (k == DungeonMob.Kind.BOSS) {
                    head.addOrReplaceChild("crown", CubeListBuilder.create().texOffs(0, 64).addBox(-4, -10, -4, 8, 3, 8, new CubeDeformation(0.6f)), PartPose.ZERO);
                    body.addOrReplaceChild("cape", box(32, 64, -6, 0, 0, 12, 16, 1), PartPose.offsetAndRotation(0, 0, 3.6f, 0.15f, 0, 0));
                }
            }
            case CRAWLER -> {
                PartDefinition body = root.addOrReplaceChild("body", box(0, 0, -4, -3, -6, 8, 6, 12), PartPose.offset(0, 16, 0));
                body.addOrReplaceChild("spikes", box(32, 18, -0.5f, -7, -5, 1, 4, 10), PartPose.ZERO);
                body.addOrReplaceChild("tail", box(0, 30, -1, -1, 0, 2, 2, 10), PartPose.offsetAndRotation(0, -1, 5, 0.6f, 0, 0));
                root.addOrReplaceChild("head", box(0, 18, -3, -2.5f, -6, 6, 5, 6), PartPose.offset(0, 16, -6));
                for (int i = 0; i < 6; i++) {
                    boolean l = i % 2 == 0;
                    root.addOrReplaceChild("leg" + i, box(24, 18, -1, 0, -1, 2, 8, 2), PartPose.offsetAndRotation(l ? 3.5f : -3.5f, 17, (i / 2 - 1) * 4, 0, 0, l ? -0.5f : 0.5f));
                }
            }
            case WISP -> {
                PartDefinition core = root.addOrReplaceChild("body", CubeListBuilder.create(), PartPose.offset(0, 8, 0));
                core.addOrReplaceChild("head", box(0, 0, -4, -8, -4, 8, 8, 8), PartPose.ZERO);
                core.addOrReplaceChild("robe", box(0, 16, -3, 0, -3, 6, 9, 6), PartPose.ZERO);
                PartDefinition ring = core.addOrReplaceChild("ring", CubeListBuilder.create(), PartPose.offset(0, -4, 0));
                for (int i = 0; i < 4; i++) ring.addOrReplaceChild("shard" + i, box(32, 0, -1, -3, -8, 2, 6, 2), PartPose.rotation(0, i * Mth.HALF_PI, 0));
            }
        }
        return LayerDefinition.create(mesh, 64, k == DungeonMob.Kind.BOSS ? 96 : 64);
    }

    private static class Model extends HierarchicalModel<DungeonMob> {
        private final ModelPart root;

        Model(ModelPart root) {
            this.root = root;
        }

        @Override
        public ModelPart root() {
            return root;
        }

        @Override
        public void setupAnim(DungeonMob m, float walk, float speed, float age, float yaw, float pitch) {
            root.getAllParts().forEach(ModelPart::resetPose);
            float swing = Mth.cos(walk * 0.66f) * speed, hit = Mth.sin(attackTime * Mth.PI), up = m.windingUp() ? 1 : 0;
            if (m.kind == DungeonMob.Kind.WISP) {
                ModelPart body = root.getChild("body");
                body.y += Mth.sin(age * 0.1f) * 2;
                body.yRot = yaw * Mth.DEG_TO_RAD;
                body.getChild("ring").yRot = age * (up > 0 ? 0.5f : 0.08f);
                body.getChild("robe").xRot = 0.15f + Mth.sin(age * 0.08f) * 0.1f;
                return;
            }
            ModelPart head = root.getChild("head");
            head.yRot = yaw * Mth.DEG_TO_RAD;
            head.xRot = pitch * Mth.DEG_TO_RAD;
            if (m.kind == DungeonMob.Kind.CRAWLER) {
                for (int i = 0; i < 6; i++) root.getChild("leg" + i).xRot = Mth.cos(walk * 1.2f + i * 2.1f) * speed;
                root.getChild("body").xRot = -0.25f * up;
                head.xRot -= 0.5f * hit;
                return;
            }
            ModelPart right = root.getChild("right_arm"), left = root.getChild("left_arm");
            right.xRot = -swing * 0.8f - hit * 1.8f - up * 2.6f;
            left.xRot = swing * 0.8f - up * 2.6f;
            right.zRot = 0.08f + Mth.cos(age * 0.07f) * 0.04f;
            left.zRot = -right.zRot;
            root.getChild("right_leg").xRot = swing;
            root.getChild("left_leg").xRot = -swing;
            if (m.kind == DungeonMob.Kind.BOSS) root.getChild("body").getChild("cape").xRot = 0.15f + speed * 0.6f + Mth.sin(age * 0.06f) * 0.05f;
        }
    }

    private static class Renderer extends MobRenderer<DungeonMob, Model> {
        private static final Map<String, ResourceLocation> TEXTURES = new java.util.HashMap<>();

        Renderer(EntityRendererProvider.Context context, ModelLayerLocation layer, DungeonMob.Kind k) {
            super(context, new Model(context.bakeLayer(layer)), k.width * 0.7f);
            // Eyes, runes and cracks glow in the dark.
            addLayer(new RenderLayer<>(this) {
                @Override
                public void render(com.mojang.blaze3d.vertex.PoseStack pose, MultiBufferSource buffers, int light, DungeonMob m, float a, float b, float c, float d, float e, float f) {
                    getParentModel().renderToBuffer(pose, buffers.getBuffer(RenderType.eyes(texture(m, "_eyes"))), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
                }
            });
        }

        private static ResourceLocation texture(DungeonMob m, String end) {
            return TEXTURES.computeIfAbsent(name(m.kind) + "_" + m.theme().id() + end, n -> DungeonBlocks.id("textures/entity/" + n + ".png"));
        }

        @Override
        public ResourceLocation getTextureLocation(DungeonMob m) {
            return texture(m, "");
        }
    }
}
