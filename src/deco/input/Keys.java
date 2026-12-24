package deco.input;

import deco.Deco;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
abstract class Keys {
    @Inject(method="keyPress", at=@At("HEAD"), cancellable=true)
    private void key(long window, int action, KeyEvent event, CallbackInfo ci) {
        if (action != 0 && Deco.key(event.key(), event.repeat())) ci.cancel();
    }
}
