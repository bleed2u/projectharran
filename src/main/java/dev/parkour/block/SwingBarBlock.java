package dev.parkour.block;

import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.FabricBlockSettings;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.EnumProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;

/**
 * Горизонтальная перекладина (как в Dying Light 2): за неё цепляются в прыжке двумя руками, раскачиваются
 * и отпускают прыжком вперёд. Ставится поперёк взгляда. Логика раскачивания в client/SwingBars и ParkourController.
 */
public class SwingBarBlock extends Block {
    public static final EnumProperty<Direction.Axis> AXIS = Properties.HORIZONTAL_AXIS;
    /** Высота оси перекладины над низом блока (центр сечения 11..14 из 16). */
    public static final double BAR_Y = 12.5 / 16.0;

    private static final VoxelShape SHAPE_X = Block.createCuboidShape(0, 11, 6.5, 16, 14, 9.5);
    private static final VoxelShape SHAPE_Z = Block.createCuboidShape(6.5, 11, 0, 9.5, 14, 16);

    public static Block BLOCK;
    public static Item ITEM;

    public SwingBarBlock(Settings settings) {
        super(settings);
        setDefaultState(getDefaultState().with(AXIS, Direction.Axis.X));
    }

    public static void register() {
        BLOCK = Registry.register(Registries.BLOCK, new Identifier("parkour", "swing_bar"),
                new SwingBarBlock(FabricBlockSettings.create().strength(2.5f, 6f).requiresTool().nonOpaque()));
        ITEM = Registry.register(Registries.ITEM, new Identifier("parkour", "swing_bar"),
                new BlockItem(BLOCK, new Item.Settings()));
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.BUILDING_BLOCKS).register(e -> e.add(ITEM));
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(AXIS);
    }

    @Override
    public BlockState getPlacementState(ItemPlacementContext ctx) {
        // перекладина идёт поперёк взгляда: смотришь на север - она вдоль оси X
        return getDefaultState().with(AXIS, ctx.getHorizontalPlayerFacing().rotateYClockwise().getAxis());
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext ctx) {
        return state.get(AXIS) == Direction.Axis.X ? SHAPE_X : SHAPE_Z;
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockView world, BlockPos pos, ShapeContext ctx) {
        return getOutlineShape(state, world, pos, ctx);
    }
}
