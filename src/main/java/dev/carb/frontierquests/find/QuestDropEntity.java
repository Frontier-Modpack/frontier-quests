package dev.carb.frontierquests.find;

import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.quest.Quests;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import dev.carb.frontierquests.api.quest.GiveResult;

/** Looks like an item but is not an ItemEntity: walking over it and hoppers cannot collect it. */
public final class QuestDropEntity extends Entity {
    private static final EntityDataAccessor<String> QUEST = SynchedEntityData.defineId(QuestDropEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Optional<UUID>> OWNER = SynchedEntityData.defineId(QuestDropEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<ItemStack> ICON = SynchedEntityData.defineId(QuestDropEntity.class, EntityDataSerializers.ITEM_STACK);
    private long expires;

    public QuestDropEntity(EntityType<? extends QuestDropEntity> type, Level level) {
        super(type, level);
        setInvulnerable(true);
    }

    public void setup(Quest quest, UUID owner, long now) {
        entityData.set(QUEST, quest.id());
        entityData.set(OWNER, Optional.of(owner));
        entityData.set(ICON, quest.icon().map(i -> i.toStack(1)).filter(i -> !i.isEmpty()).orElseGet(() -> new ItemStack(Items.PAPER)));
        expires = now + DropClaims.LIFETIME;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(QUEST, "");
        builder.define(OWNER, Optional.empty());
        builder.define(ICON, new ItemStack(Items.PAPER));
    }

    public String questId() { return entityData.get(QUEST); }
    public Optional<UUID> owner() { return entityData.get(OWNER); }
    public ItemStack icon() { return entityData.get(ICON); }

    public boolean belongsTo(ServerPlayer player) {
        return owner().map(id -> id.equals(player.getUUID())).orElse(false);
    }

    @Override
    public boolean isPickable() { return true; }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (level().isClientSide)
            return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer sp) || isRemoved())
            return InteractionResult.PASS;
        if (!belongsTo(sp)) {
            sp.displayClientMessage(Component.translatable("frontier_quests.message.not_yours"), true);
            return InteractionResult.FAIL;
        }
        Quest quest = Quests.book().quest(questId());
        if (quest == null
                || quest.start().stream().noneMatch(s -> s.def() instanceof dev.carb.frontierquests.api.task.KillTask)
                || QuestStates.hasReceived(sp, quest)) {
            discard();
            return InteractionResult.FAIL;
        }
        if (sp.server.overworld().getGameTime() >= expires || !QuestStates.requirementsMet(sp, quest))
            return InteractionResult.FAIL;
        if (QuestFinds.acceptFound(sp, questId()) != GiveResult.OK)
            return InteractionResult.FAIL;
        discard();
        return InteractionResult.SUCCESS;
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && (owner().isEmpty() || level().getServer().overworld().getGameTime() >= expires)) {
            discard();
            return;
        }
        if (!isNoGravity())
            setDeltaMovement(getDeltaMovement().add(0, -0.04, 0));
        move(MoverType.SELF, getDeltaMovement());
        setDeltaMovement(getDeltaMovement().multiply(onGround() ? 0.6 : 0.98, 0.98, onGround() ? 0.6 : 0.98));
        if (onGround()) setDeltaMovement(getDeltaMovement().multiply(1, -0.5, 1));
    }

    @Override
    public void remove(RemovalReason reason) {
        if (reason.shouldDestroy() && !level().isClientSide && level().getServer() != null)
            owner().ifPresent(id -> DropClaims.get(level().getServer()).release(id, questId(), getUUID()));
        super.remove(reason);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putString("quest", questId());
        owner().ifPresent(id -> tag.putUUID("questOwner", id));
        tag.putLong("expires", expires);
        tag.put("icon", icon().save(registryAccess()));
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        entityData.set(QUEST, tag.getString("quest"));
        entityData.set(OWNER, tag.hasUUID("questOwner") ? Optional.of(tag.getUUID("questOwner")) : Optional.empty());
        entityData.set(ICON, ItemStack.parseOptional(registryAccess(), tag.getCompound("icon")));
        expires = tag.getLong("expires");
    }
}
