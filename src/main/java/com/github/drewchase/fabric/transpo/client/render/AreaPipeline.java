package com.github.drewchase.fabric.transpo.client.render;
//? if >=1.21.5 {

/*import com.github.drewchase.fabric.transpo.Transpo;
import com.github.drewchase.fabric.transpo.platform.ClientOnly;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
//? if >=26.1 {
/^import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.platform.CompareOp;
^///?} else
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;

import java.util.OptionalDouble;
import java.util.OptionalInt;

/^* How Minecraft 1.21.5 and newer draw the pump areas: see-through, from both sides, and without hiding anything behind them. ^/
@ClientOnly
final class AreaPipeline {
    private static final RenderPipeline VISIBLE = pipeline("pump_area", false);
    /^* The parts behind something else. ^/
    private static final RenderPipeline HIDDEN = pipeline("pump_area_hidden", true);

    private AreaPipeline() {
    }

    private static RenderPipeline pipeline(String name, boolean hidden) {
        return RenderPipeline.builder()
                //? if >=26.3 {
                /^.withBindGroupLayout(net.minecraft.client.renderer.BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(net.minecraft.client.renderer.BindGroupLayouts.DYNAMIC_TRANSFORMS)
                ^///?} elif >=26.2 {
                /^.withBindGroupLayout(net.minecraft.client.renderer.BindGroupLayouts.MATRICES_PROJECTION)
                ^///?} elif >=1.21.6 {
                .withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
                .withUniform("Projection", UniformType.UNIFORM_BUFFER)
                //?} else {
                /^.withUniform("ModelViewMat", UniformType.MATRIX4X4)
                .withUniform("ProjMat", UniformType.MATRIX4X4)
                .withUniform("ColorModulator", UniformType.VEC4)
                ^///?}
                .withLocation(Transpo.id("pipeline/" + name))
                .withVertexShader("core/position_color")
                .withFragmentShader("core/position_color")
                //? if >=26.2 {
                /^.withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
                .withPrimitiveTopology(com.mojang.blaze3d.PrimitiveTopology.QUADS)
                ^///?} else
                .withVertexFormat(DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS)
                //? if >=26.2 {
                /^// What is closer has the greater depth here.
                .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                .withDepthStencilState(new DepthStencilState(hidden ? CompareOp.LESS_THAN : CompareOp.GREATER_THAN_OR_EQUAL, false, 1F, 4F))
                ^///?} elif >=26.1 {
                /^.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                .withDepthStencilState(new DepthStencilState(hidden ? CompareOp.GREATER_THAN : CompareOp.LESS_THAN_OR_EQUAL, false, -1F, -4F))
                ^///?} else {
                .withBlend(BlendFunction.TRANSLUCENT)
                .withDepthTestFunction(hidden ? DepthTestFunction.GREATER_DEPTH_TEST : DepthTestFunction.LEQUAL_DEPTH_TEST)
                .withDepthWrite(false)
                .withDepthBias(-1F, -4F)
                //?}
                .withCull(false)
                .build();
    }

    //? if >=26.2 {
    /^private static final com.mojang.blaze3d.vertex.ByteBufferBuilder BYTES = new com.mojang.blaze3d.vertex.ByteBufferBuilder(4096);

    static com.mojang.blaze3d.vertex.BufferBuilder begin() {
        return new com.mojang.blaze3d.vertex.BufferBuilder(BYTES, com.mojang.blaze3d.PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_COLOR);
    }

    static void draw(MeshData mesh, boolean hidden) {
        var device = RenderSystem.getDevice();
        try (mesh; GpuBuffer vertices = device.createBuffer(() -> "Transpo pump area", GpuBuffer.USAGE_VERTEX, mesh.vertexBuffer())) {
            RenderTarget target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
            int count = mesh.drawState().indexCount();
            RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(mesh.drawState().primitiveTopology());
            GpuBuffer index = indices.getBuffer(count);
            var transforms = RenderSystem.getDynamicUniforms().writeTransform(RenderSystem.getModelViewMatrixCopy());
            //? if >=26.4 {
            /^¹try (RenderPass pass = device.createCommandEncoder().createRenderPass(() -> "Transpo pump area", net.minecraft.client.renderer.RenderPassLayouts.COLOR_DEPTH, target.getColorTextureView(), java.util.Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
            ¹^///?} else
            try (RenderPass pass = device.createCommandEncoder().createRenderPass(() -> "Transpo pump area", target.getColorTextureView(), java.util.Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
                //? if >=26.4 {
                /^¹pass.setPipeline(RenderSystem.getCompiledPipeline(hidden ? HIDDEN : VISIBLE, pass.activeSubpass()));
                ¹^///?} elif >=26.3 {
                /^¹pass.setPipeline(RenderSystem.getCompiledPipeline(hidden ? HIDDEN : VISIBLE));
                ¹^///?} else
                pass.setPipeline(hidden ? HIDDEN : VISIBLE);
                RenderSystem.bindDefaultUniforms(pass);
                pass.setUniform("DynamicTransforms", transforms);
                pass.setVertexBuffer(0, vertices.slice());
                pass.setIndexBuffer(index, indices.type());
                pass.drawIndexed(count, 1, 0, 0, 0);
            }
        }
    }
    ^///?} else {
    static void draw(MeshData mesh, boolean hidden) {
        try (mesh) {
            RenderPipeline pipeline = hidden ? HIDDEN : VISIBLE;
            RenderTarget target = Minecraft.getInstance().getMainRenderTarget();
            int count = mesh.drawState().indexCount();
            GpuBuffer vertices = pipeline.getVertexFormat().uploadImmediateVertexBuffer(mesh.vertexBuffer());
            RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(mesh.drawState().mode());
            GpuBuffer index = indices.getBuffer(count);
            //? if >=1.21.6 {
            var transforms = RenderSystem.getDynamicUniforms().writeTransform(RenderSystem.getModelViewMatrix(), new org.joml.Vector4f(1, 1, 1, 1), new org.joml.Vector3f(), new org.joml.Matrix4f()/^¹? if <1.21.11 {¹^/, 1F/^¹?}¹^/);
            try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Transpo pump area", target.getColorTextureView(), OptionalInt.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
                pass.setPipeline(pipeline);
                RenderSystem.bindDefaultUniforms(pass);
                pass.setUniform("DynamicTransforms", transforms);
                pass.setVertexBuffer(0, vertices);
                pass.setIndexBuffer(index, indices.type());
                pass.drawIndexed(0, 0, count, 1);
            }
            //?} else {
            /^try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(target.getColorTexture(), OptionalInt.empty(), target.getDepthTexture(), OptionalDouble.empty())) {
                pass.setPipeline(pipeline);
                pass.setVertexBuffer(0, vertices);
                pass.setIndexBuffer(index, indices.type());
                pass.drawIndexed(0, count);
            }
            ^///?}
        }
    }
    //?}
}
*///?}
