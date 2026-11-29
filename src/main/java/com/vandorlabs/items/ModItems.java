package com.vandorlabs.items;

import com.vandorlabs.VandorLabs;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@Mod.EventBusSubscriber(modid = VandorLabs.MODID)
public final class ModItems {
    public static final Item REDSTONE_TRANSMITTER = new ItemRedstoneTransmitter();
    public static final Item ACCESS_CARD = new ItemDesignToken("access_card");
    public static final Item DATA_CHIP = new ItemDesignToken("data_chip");
    public static final Item NAVIGATION_DATA_MODULE = new ItemNavigationDataModule();
    public static final Item BATTERY_MODULE = new ItemBatteryModule();
    public static final Item BLANK_MODULE = new Item()
            .setRegistryName(VandorLabs.MODID, "blank_module")
            .setUnlocalizedName("vandorlabs.blank_module")
            .setCreativeTab(VandorLabs.VANDOR_LABS_TAB);
    public static final Item SPEED_MODULE = new Item().setRegistryName(VandorLabs.MODID, "speed_autopilot_module")
            .setUnlocalizedName("vandorlabs.speed_autopilot_module").setCreativeTab(VandorLabs.VANDOR_LABS_TAB);
    // Existing saves keep the original item ID and their navigation settings.
    public static final Item AUTOPILOT_MODULE = new Item()
            .setRegistryName(VandorLabs.MODID, "autopilot_module")
            .setUnlocalizedName("vandorlabs.autopilot_module")
            .setCreativeTab(VandorLabs.VANDOR_LABS_TAB);
    public static final Item PROGRAMMABLE_MATTER_INGOT = new Item()
            .setRegistryName(VandorLabs.MODID, "programmable_matter_ingot")
            .setUnlocalizedName("vandorlabs.programmable_matter_ingot")
            .setCreativeTab(VandorLabs.VANDOR_LABS_TAB);
    public static final Item PROGRAMMABLE_PLATE = new Item()
            .setRegistryName(VandorLabs.MODID, "programmable_plate")
            .setUnlocalizedName("vandorlabs.programmable_plate")
            .setCreativeTab(VandorLabs.VANDOR_LABS_TAB);
    public static final Item INDUSTRIAL_ALLOY_INGOT = new Item()
            .setRegistryName(VandorLabs.MODID, "industrial_alloy_ingot")
            .setUnlocalizedName("vandorlabs.industrial_alloy_ingot")
            .setCreativeTab(VandorLabs.VANDOR_LABS_TAB);
    public static final Item INFUSER_CORE = new Item().setRegistryName(VandorLabs.MODID,"infuser_core").setUnlocalizedName("vandorlabs.infuser_core").setCreativeTab(VandorLabs.VANDOR_LABS_TAB);
    public static final Item CONFIGURIZER = new ItemConfigurizer();
    public static final Item ALIGNIFIER = new ItemAlignifier();
    public static final Item DUPLIFIER = new ItemDuplifier();

    public static final ItemProgrammableArmor PROGRAMMABLE_HELMET = new ItemProgrammableArmor("programmable_helmet", net.minecraft.inventory.EntityEquipmentSlot.HEAD);
    public static final ItemProgrammableArmor PROGRAMMABLE_CHESTPLATE = new ItemProgrammableArmor("programmable_chestplate", net.minecraft.inventory.EntityEquipmentSlot.CHEST);
    public static final ItemProgrammableArmor PROGRAMMABLE_LEGGINGS = new ItemProgrammableArmor("programmable_leggings", net.minecraft.inventory.EntityEquipmentSlot.LEGS);
    public static final ItemProgrammableArmor PROGRAMMABLE_BOOTS = new ItemProgrammableArmor("programmable_boots", net.minecraft.inventory.EntityEquipmentSlot.FEET);

    private ModItems() { }

    @SubscribeEvent
    public static void registerItems(RegistryEvent.Register<Item> event) {
        event.getRegistry().register(REDSTONE_TRANSMITTER);
        event.getRegistry().register(ACCESS_CARD);
        event.getRegistry().register(DATA_CHIP);
        event.getRegistry().register(BLANK_MODULE);
        event.getRegistry().register(BATTERY_MODULE);
        event.getRegistry().register(NAVIGATION_DATA_MODULE);
        event.getRegistry().register(AUTOPILOT_MODULE);
        event.getRegistry().register(SPEED_MODULE);
        event.getRegistry().register(PROGRAMMABLE_MATTER_INGOT);
        event.getRegistry().register(PROGRAMMABLE_PLATE);
        event.getRegistry().register(INDUSTRIAL_ALLOY_INGOT);
        event.getRegistry().register(INFUSER_CORE);
        event.getRegistry().register(CONFIGURIZER);
        event.getRegistry().register(ALIGNIFIER);
        event.getRegistry().register(DUPLIFIER);
        event.getRegistry().register(PROGRAMMABLE_HELMET);
        event.getRegistry().register(PROGRAMMABLE_CHESTPLATE);
        event.getRegistry().register(PROGRAMMABLE_LEGGINGS);
        event.getRegistry().register(PROGRAMMABLE_BOOTS);

    }

    @SubscribeEvent
    @SideOnly(Side.CLIENT)
    public static void registerModels(ModelRegistryEvent event) {
        DATA_CHIP.addPropertyOverride(new ResourceLocation(VandorLabs.MODID,"chip_type"),(stack,world,entity)->ItemDesignToken.chipAppearance(stack));
        ModelLoader.setCustomModelResourceLocation(NAVIGATION_DATA_MODULE,0,new ModelResourceLocation(NAVIGATION_DATA_MODULE.getRegistryName(),"inventory"));
        ModelLoader.setCustomModelResourceLocation(BATTERY_MODULE, 0, new ModelResourceLocation(BATTERY_MODULE.getRegistryName(), "inventory"));
        ModelLoader.setCustomModelResourceLocation(BLANK_MODULE, 0,
                new ModelResourceLocation(BLANK_MODULE.getRegistryName(), "inventory"));
        ModelLoader.setCustomModelResourceLocation(SPEED_MODULE, 0,new ModelResourceLocation(SPEED_MODULE.getRegistryName(),"inventory"));
        ModelLoader.setCustomModelResourceLocation(AUTOPILOT_MODULE, 0,
                new ModelResourceLocation(AUTOPILOT_MODULE.getRegistryName(), "inventory"));
        for(int i=0;i<4;i++)ModelLoader.setCustomModelResourceLocation(REDSTONE_TRANSMITTER,i,new ModelResourceLocation(new ResourceLocation(VandorLabs.MODID,"redstone_transmitter_"+ItemRedstoneTransmitter.VARIANTS[i]),"inventory"));
        for(Item token:new Item[]{ACCESS_CARD,DATA_CHIP})for(int i=0;i<ItemDesignToken.DESIGNS.length;i++)
            ModelLoader.setCustomModelResourceLocation(token,i,new ModelResourceLocation(
                    new ResourceLocation(VandorLabs.MODID,token.getRegistryName().getResourcePath()+"_"+ItemDesignToken.DESIGNS[i]),"inventory"));
        ModelLoader.setCustomModelResourceLocation(PROGRAMMABLE_MATTER_INGOT, 0,
                new ModelResourceLocation(PROGRAMMABLE_MATTER_INGOT.getRegistryName(), "inventory"));
        ModelLoader.setCustomModelResourceLocation(PROGRAMMABLE_PLATE, 0,
                new ModelResourceLocation(PROGRAMMABLE_PLATE.getRegistryName(), "inventory"));
        ModelLoader.setCustomModelResourceLocation(INDUSTRIAL_ALLOY_INGOT, 0,
                new ModelResourceLocation(INDUSTRIAL_ALLOY_INGOT.getRegistryName(), "inventory"));
        ModelLoader.setCustomModelResourceLocation(INFUSER_CORE,0,new ModelResourceLocation(INFUSER_CORE.getRegistryName(),"inventory"));
        ALIGNIFIER.addPropertyOverride(new ResourceLocation(VandorLabs.MODID,"alignment_mode"),(stack,world,entity)->ItemAlignifier.mode(stack));
        ModelLoader.setCustomModelResourceLocation(ALIGNIFIER,0,new ModelResourceLocation(ALIGNIFIER.getRegistryName(),"inventory"));
        ModelLoader.setCustomModelResourceLocation(CONFIGURIZER, 0,
                new ModelResourceLocation(CONFIGURIZER.getRegistryName(), "inventory"));
        ModelLoader.setCustomModelResourceLocation(PROGRAMMABLE_HELMET, 0,
                new ModelResourceLocation(PROGRAMMABLE_HELMET.getRegistryName(), "inventory"));
        ModelLoader.setCustomModelResourceLocation(PROGRAMMABLE_CHESTPLATE, 0,
                new ModelResourceLocation(PROGRAMMABLE_CHESTPLATE.getRegistryName(), "inventory"));
        ModelLoader.setCustomModelResourceLocation(PROGRAMMABLE_LEGGINGS, 0,
                new ModelResourceLocation(PROGRAMMABLE_LEGGINGS.getRegistryName(), "inventory"));
        ModelLoader.setCustomModelResourceLocation(PROGRAMMABLE_BOOTS, 0,
                new ModelResourceLocation(PROGRAMMABLE_BOOTS.getRegistryName(), "inventory"));
        for (ItemProgrammableArmor armor : new ItemProgrammableArmor[]{PROGRAMMABLE_HELMET,
                PROGRAMMABLE_CHESTPLATE, PROGRAMMABLE_LEGGINGS, PROGRAMMABLE_BOOTS}) {
            java.util.List<ResourceLocation> variants = new java.util.ArrayList<>();
            for (ArmorTextures.Entry entry : ArmorTextures.ALL)
                if (entry.slot == armor.armorType) variants.add(new ResourceLocation(entry.model));
            ModelLoader.registerItemVariants(armor, variants.toArray(new ResourceLocation[0]));
        }
        ResourceLocation off = new ResourceLocation(VandorLabs.MODID, "duplifier_off");
        ResourceLocation on = new ResourceLocation(VandorLabs.MODID, "duplifier_on");
        ResourceLocation multi = new ResourceLocation(VandorLabs.MODID, "duplifier_multi");
        ModelLoader.registerItemVariants(DUPLIFIER, off, on, multi);
        ModelLoader.setCustomMeshDefinition(DUPLIFIER, stack ->
                new ModelResourceLocation(!ItemDuplifier.hasCopy(stack) ? off
                        : DuplifierApplyOptions.connected(stack) ? multi : on,
                        "inventory"));
    }
}
