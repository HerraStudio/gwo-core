package com.sgr792.gwo.client.hud;

import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.modular.TacticalStanceEligibility;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import java.util.function.BiFunction;

/** One render-thread entry, invalidated immediately by immutable component or definition replacement. */
final class HudEligibilityCache {
    private ItemStack stack;
    private CustomData data;
    private GunDefinition definition;
    private boolean empty;
    private TacticalStanceEligibility.Result result;
    private final BiFunction<ItemStack,GunDefinition,TacticalStanceEligibility.Result> evaluate;
    HudEligibilityCache(){this(TacticalStanceEligibility::evaluate);}
    HudEligibilityCache(BiFunction<ItemStack,GunDefinition,TacticalStanceEligibility.Result> evaluate){this.evaluate=evaluate;}
    TacticalStanceEligibility.Result get(ItemStack current,GunDefinition currentDefinition){
        CustomData currentData=current.get(DataComponents.CUSTOM_DATA);
        return resolve(current,currentData,currentDefinition,current.isEmpty());
    }
    TacticalStanceEligibility.Result resolve(ItemStack current,CustomData currentData,GunDefinition currentDefinition,boolean currentEmpty){
        if(result==null||stack!=current||data!=currentData||definition!=currentDefinition||empty!=currentEmpty){
            result=evaluate.apply(current,currentDefinition);
            stack=current;data=currentData;definition=currentDefinition;empty=currentEmpty;
        }
        return result;
    }
}
