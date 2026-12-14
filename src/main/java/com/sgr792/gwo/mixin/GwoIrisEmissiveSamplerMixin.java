package com.sgr792.gwo.mixin;

import com.sgr792.gwo.compat.IrisCompatLog;
import java.util.function.IntSupplier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Let Iris allocate the emission sampler so it cannot collide with shader-pack texture units. */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.pipeline.programs.ExtendedShader", remap = false)
public abstract class GwoIrisEmissiveSamplerMixin {
    @ModifyArg(method = "<init>", at = @At(value = "INVOKE",
            target = "Ljava/util/function/BiConsumer;accept(Ljava/lang/Object;Ljava/lang/Object;)V"),
            index = 0, require = 0)
    private Object gwo$registerEmission(Object holder) {
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.gl.sampler.SamplerHolder");
            api.getMethod("addDynamicSampler", IntSupplier.class, String[].class).invoke(holder,
                    (IntSupplier) () -> 0, new String[]{"GwoEmissiveSampler"});
            for (String name : new String[]{"GwoSurfaceMask", "GwoSurfaceLayer1", "GwoSurfaceLayer2"})
                api.getMethod("addDynamicSampler", IntSupplier.class, String[].class).invoke(holder,
                        (IntSupplier) () -> 0, new String[]{name});
        } catch (ReflectiveOperationException | LinkageError failure) {
            IrisCompatLog.warnOnce("emissive sampler registration", failure);
        }
        return holder;
    }
}
