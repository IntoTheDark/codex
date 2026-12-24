package deco.input;

import deco.Deco;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class Mouse {
    @Inject(method="onButton", at=@At("HEAD"), cancellable=true)
    private void button(long window, MouseButtonInfo info, int action, CallbackInfo ci) {
        if (action == 1 && Deco.mouse(info.button())) ci.cancel();
    }
}
