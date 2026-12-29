package dev.totem.locksmith.menu;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.totem.locksmith.component.KeyBinding;
import dev.totem.locksmith.component.LocksmithDataComponents;
import dev.totem.locksmith.config.LocksmithConfig;
import dev.totem.locksmith.domain.AccessMode;
import dev.totem.locksmith.domain.KeyMaterial;
import dev.totem.locksmith.domain.KeyUses;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.properties.ChestType;
import dev.totem.locksmith.item.KeyRingItem;
import dev.totem.locksmith.service.LocksmithAccessService;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.inventory.ContainerInput;
import dev.totem.locksmith.domain.LockLocation;
import dev.totem.locksmith.domain.LockRecord;
import dev.totem.locksmith.domain.MemberEntry;
import dev.totem.locksmith.domain.MemberRole;
import dev.totem.locksmith.persistence.LocksmithSavedData;
import dev.totem.locksmith.registry.LocksmithItems;
import dev.totem.locksmith.service.LocksmithAuthority;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.commands.ParseContext;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import io.netty.channel.embedded.EmbeddedChannel;

/** Regression coverage for menu-button mutations; the client never fabricates lock state. */
public final class LocksmithManagementMenuGameTest {
    private static final BlockPos CHEST = new BlockPos(2, 2, 2);

    @GameTest(maxTicks = 40)
    public void managerCannotDemoteAnotherManagerThroughCommand(GameTestHelper helper) {
        Fixture fixture = createLock(helper);
        ServerPlayer actor = helper.makeMockServerPlayerInLevel();
        ServerPlayer target = makeNamedMockPlayer(helper);
        try {
            List<MemberEntry> members = new ArrayList<>(fixture.record().members());
            members.add(new MemberEntry(actor.getUUID(), actor.getGameProfile().name(), MemberRole.MANAGER));
            members.add(new MemberEntry(target.getUUID(), target.getGameProfile().name(), MemberRole.MANAGER));
            LockRecord seeded = fixture.record().withMembers(members);
            require(helper, data(helper).replace(fixture.record(), seeded), "Could not seed managers");
            require(helper, helper.getLevel().getServer().getPlayerList().getPlayer(target.getUUID()) != null,
                    "Command target is not online");
            var chest = helper.absolutePos(CHEST);
            for (ServerPlayer player : List.of(actor, fixture.owner())) {
                player.snapTo(chest.getX() + .5, chest.getY() - 1, chest.getZ() - 2, 0, 0);
                var hit = player.pick(6.0D, 0.0F, false);
                require(helper, hit instanceof net.minecraft.world.phys.BlockHitResult blockHit
                                && blockHit.getBlockPos().equals(chest),
                        "Command actor is not looking at the lock");
            }
            String command = "locksmith member add " + target.getGameProfile().name() + " user";
            require(helper, helper.getLevel().getServer().getPlayerList().getPlayerByName(target.getGameProfile().name()) == target,
                    "Command target name does not resolve to the target player");
            for (ServerPlayer player : List.of(actor, fixture.owner())) {
                try {
                    helper.getLevel().getServer().getCommands().parseBox()
                            .parse(command, ParseContext.of(player.createCommandSourceStack())).unpack();
                } catch (CommandSyntaxException exception) {
                    throw helper.assertionException("Command did not parse: " + exception.getMessage());
                }
            }
            helper.getLevel().getServer().getCommands().performPrefixedCommand(actor.createCommandSourceStack(), command);
            require(helper, data(helper).get(seeded.id()).orElseThrow().equals(seeded),
                    "Manager command changed another manager's role or revision");
            helper.getLevel().getServer().getCommands().performPrefixedCommand(fixture.owner().createCommandSourceStack(), command);
            LockRecord changed = data(helper).get(seeded.id()).orElseThrow();
            require(helper, changed.member(target.getUUID()).orElseThrow().role() == MemberRole.USER
                            && changed.revision() > seeded.revision(),
                    "Owner command did not change the manager to a user");
            helper.getLevel().getServer().getCommands().performPrefixedCommand(actor.createCommandSourceStack(),
                    "locksmith member add " + target.getGameProfile().name() + " blocked");
            LockRecord managerChange = data(helper).get(seeded.id()).orElseThrow();
            require(helper, managerChange.member(target.getUUID()).orElseThrow().role() == MemberRole.BLOCKED
                            && managerChange.revision() > changed.revision(),
                    "Manager could not change an ordinary member's role");
        } finally {
            data(helper).remove(fixture.record().id());
            var players = helper.getLevel().getServer().getPlayerList();
            players.remove(actor);
            players.remove(target);
            players.remove(fixture.owner());
        }
        require(helper, helper.getLevel().getServer().getPlayerList().getPlayer(actor.getUUID()) == null
                        && helper.getLevel().getServer().getPlayerList().getPlayer(target.getUUID()) == null
                        && helper.getLevel().getServer().getPlayerList().getPlayer(fixture.owner().getUUID()) == null,
                "Command test left mock players in the player list");
        helper.succeed();
    }

    private static ServerPlayer makeNamedMockPlayer(GameTestHelper helper) {
        UUID id = UUID.randomUUID();
        GameProfile profile = new GameProfile(id, "lt" + id.toString().replace("-", "").substring(0, 12));
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
        var level = helper.getLevel();
        ServerPlayer player = new ServerPlayer(level.getServer(), level, profile, cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        level.getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
        return player;
    }

    @GameTest(maxTicks = 40)
    public void ownerCanChangeAccessModeFromManagementMenu(GameTestHelper helper) {
        Fixture fixture = createLock(helper);
        try {
            LocksmithManagementMenu menu = menuFor(fixture.owner(), fixture.record(), true, false);
            require(helper, menu.clickMenuButton(
                    fixture.owner(),
                    LocksmithManagementMenu.ACCESS_BASE + AccessMode.FRIENDS.ordinal()),
                    "Owner access-mode button was rejected");
            LockRecord updated = data(helper).get(fixture.record().id()).orElseThrow();
            require(helper, updated.accessMode() == AccessMode.FRIENDS,
                    "Access-mode button did not persist FRIENDS to SavedData");
        } finally {
            cleanup(helper, fixture);
        }
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void managerCannotChangeOwnerOnlyAccessMode(GameTestHelper helper) {
        Fixture fixture = createLock(helper);
        ServerPlayer manager = helper.makeMockServerPlayerInLevel();
        try {
            List<MemberEntry> members = new ArrayList<>(fixture.record().members());
            members.add(new MemberEntry(manager.getUUID(), manager.getGameProfile().name(), MemberRole.MANAGER));
            LockRecord withManager = fixture.record().withMembers(members);
            require(helper, data(helper).replace(fixture.record(), withManager),
                    "Could not seed Manager membership");

            LocksmithManagementMenu menu = menuFor(manager, withManager, false, true);
            require(helper, !menu.clickMenuButton(
                            manager,
                            LocksmithManagementMenu.ACCESS_BASE + AccessMode.PUBLIC.ordinal()),
                    "Manager bypassed owner-only access-mode control");
            LockRecord unchanged = data(helper).get(withManager.id()).orElseThrow();
            require(helper, unchanged.accessMode() == withManager.accessMode(),
                    "Rejected Manager action still changed the access mode");
        } finally {
            manager.closeContainer();
            manager.discard();
            cleanup(helper, fixture);
        }
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void issueKeyConsumesBlankAndCreatesMatchingBoundKey(GameTestHelper helper) {
        Fixture fixture = createLock(helper);
        try {
            fixture.owner().getAbilities().instabuild = false;
            fixture.owner().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(LocksmithItems.KEY_BLANK));
            int blanksBefore = countItem(fixture.owner(), LocksmithItems.KEY_BLANK);
            LocksmithManagementMenu menu = menuFor(fixture.owner(), fixture.record(), true, false);
            require(helper, menu.clickMenuButton(fixture.owner(), LocksmithManagementMenu.BIND_KEY),
                    "Issue Key button was rejected");

            LockRecord updated = data(helper).get(fixture.record().id()).orElseThrow();
            require(helper, updated.keys().size() == 1,
                    "Issue Key did not add exactly one key grant");
            require(helper, countItem(fixture.owner(), LocksmithItems.KEY_BLANK) == blanksBefore - 1,
                    "Issue Key did not consume exactly one Key Blank");

            ItemStack bound = findBoundKey(fixture.owner());
            require(helper, !bound.isEmpty(), "Issue Key did not place a Bound Key in inventory");
            KeyBinding binding = bound.get(LocksmithDataComponents.KEY_BINDING);
            require(helper, binding != null
                            && binding.lockId().equals(updated.id())
                            && binding.keyId().equals(updated.keys().getFirst().keyId())
                            && binding.epoch() == updated.keyEpoch(),
                    "Issued Bound Key metadata did not match the persisted grant");
        } finally {
            cleanup(helper, fixture);
        }
        helper.succeed();
    }

    @GameTest(maxTicks = 60)
    public void craftIssueMixAndRecycleAllMaterials(GameTestHelper helper) {
        var fixture = createLock(helper);
        var actor = fixture.owner();
        var visitor = helper.makeMockServerPlayerInLevel();
        try {
            actor.getAbilities().instabuild = false;
            var slot = KeySlot.of(visitor);
            slot.set(new ItemStack(LocksmithItems.KEY_RING));
            var current = fixture.record();
            for (var material : KeyMaterial.values()) {
                var input = switch (material) {
                    case IRON -> blankPattern(Items.IRON_NUGGET);
                    case COPPER -> blankPattern(Items.COPPER_INGOT);
                    case GOLD -> blankPattern(Items.GOLD_NUGGET);
                    case NETHERITE -> CraftingInput.of(1, 2, List.of(
                            new ItemStack(Items.NETHERITE_INGOT), new ItemStack(LocksmithItems.KEY_BLANK)));
                };
                var blank = craft(helper, input);
                int count = material == KeyMaterial.NETHERITE ? 1 : 2;
                require(helper, blank.is(LocksmithItems.blank(material)) && blank.getCount() == count,
                        "Wrong blank recipe for " + material);
                require(helper, !slot.mayPlace(blank), "Blank granted equipment access");
                actor.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                actor.setItemInHand(InteractionHand.OFF_HAND, blank);
                var menu = menuFor(actor, current, true, false);
                require(helper, menu.clickMenuButton(actor, LocksmithManagementMenu.BIND_KEY),
                        "Cannot issue " + material + " from offhand");
                actor.closeContainer();
                current = data(helper).get(current.id()).orElseThrow();
                var grant = current.keys().getLast();
                require(helper, grant.material() == material && actor.getOffhandItem().getCount() == count - 1,
                        "Wrong material or consumption for " + material);
                var view = LocksmithManagementMenuOpener.snapshot(actor, current, true, false);
                require(helper, view.keys().getLast().material() == material, "Menu lost material");
                var key = findBoundKey(actor);
                require(helper, key.is(LocksmithItems.bound(material)) && slot.mayPlace(key)
                        && key.get(LocksmithDataComponents.KEY_BINDING).keyId().equals(grant.keyId()),
                        "Wrong bound item for " + material);
                require(helper, grant.uses().limit() == material.defaultUses()
                        && grant.uses().equals(key.getOrDefault(LocksmithDataComponents.KEY_USES, KeyUses.UNLIMITED))
                        && !key.isDamageableItem(), "Default grant or item counter mismatch");
                var recycled = craft(helper, CraftingInput.of(1, 1, List.of(key.copy())));
                require(helper, recycled.is(LocksmithItems.blank(material)) && recycled.getCount() == 1
                        && !recycled.has(LocksmithDataComponents.KEY_BINDING), "Invalid recycled key");
                visitor.inventoryMenu.setCarried(key.split(1));
                visitor.inventoryMenu.clicked(slot.index, 1, ContainerInput.PICKUP, visitor);
                require(helper, visitor.inventoryMenu.getCarried().isEmpty()
                        && LocksmithAccessService.playerActor(visitor, current).heldKeys().size() == current.keys().size(),
                        "Mixed ring failed to recognize " + material);
            }
            require(helper, KeyRingItem.keys(slot.getItem()).size() == 4, "Mixed ring lost keys");
        } finally {
            helper.getLevel().getServer().getPlayerList().remove(visitor);
            cleanup(helper, fixture);
        }
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void fullCreativeInventoryAndConfiguredLimitDoNotMintGrants(GameTestHelper helper) {
        var fixture = createLock(helper);
        var previous = LocksmithConfig.active();
        var player = fixture.owner();
        try {
            LocksmithConfig.install(new LocksmithConfig(true, false, 128, 32, 1, 128));
            player.getAbilities().instabuild = true;
            for (int i = 0; i < 36; i++) player.getInventory().setItem(i, new ItemStack(Items.STONE));
            var blank = LocksmithItems.blank(KeyMaterial.NETHERITE);
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(blank));
            var menu = menuFor(player, fixture.record(), true, false);
            require(helper, !menu.clickMenuButton(player, LocksmithManagementMenu.BIND_KEY)
                            && data(helper).get(fixture.record().id()).orElseThrow().equals(fixture.record()),
                    "Creative overflow left a grant without a key");
            player.getInventory().setItem(10, ItemStack.EMPTY);
            require(helper, menu.clickMenuButton(player, LocksmithManagementMenu.BIND_KEY)
                            && player.getInventory().getItem(10).is(LocksmithItems.bound(KeyMaterial.NETHERITE))
                            && player.getOffhandItem().is(blank), "Could not deliver creative key");
            var first = data(helper).get(fixture.record().id()).orElseThrow();
            player.getAbilities().instabuild = false;
            player.getInventory().setItem(11, ItemStack.EMPTY);
            require(helper, !menuFor(player, first, true, false).clickMenuButton(player, LocksmithManagementMenu.BIND_KEY)
                            && data(helper).get(first.id()).orElseThrow().equals(first) && player.getOffhandItem().is(blank),
                    "Configured key limit ignored");
        } finally {
            LocksmithConfig.install(previous);
            cleanup(helper, fixture);
        }
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void commandChoosesMainHandMaterial(GameTestHelper helper) {
        var fixture = createLock(helper);
        try {
            var player = fixture.owner();
            var chest = helper.absolutePos(CHEST);
            player.snapTo(chest.getX() + .5, chest.getY() - 1, chest.getZ() - 2, 0, 0);
            player.getAbilities().instabuild = false;
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(LocksmithItems.blank(KeyMaterial.GOLD)));
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(LocksmithItems.blank(KeyMaterial.COPPER)));
            helper.getLevel().getServer().getCommands().performPrefixedCommand(player.createCommandSourceStack(),
                    "locksmith key bind");
            require(helper, findBoundKey(player).is(LocksmithItems.bound(KeyMaterial.GOLD))
                    && player.getOffhandItem().is(LocksmithItems.blank(KeyMaterial.COPPER))
                    && data(helper).get(fixture.record().id()).orElseThrow().keys().getFirst().material() == KeyMaterial.GOLD,
                    "Command did not prefer the main-hand blank");
            helper.getLevel().getServer().getCommands().performPrefixedCommand(player.createCommandSourceStack(),
                    "locksmith key bind 5");
            require(helper, data(helper).get(fixture.record().id()).orElseThrow().keys().getLast().uses()
                    .equals(new KeyUses(5, 5)), "Command lost custom use count");
        } finally {
            cleanup(helper, fixture);
        }
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void openingDoubleChestChargesOnceAndExhaustsAllCopies(GameTestHelper helper) {
        var left = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.TYPE, ChestType.LEFT);
        helper.setBlock(CHEST, left);
        helper.setBlock(CHEST.relative(ChestBlock.getConnectedDirection(left)), left.setValue(ChestBlock.TYPE, ChestType.RIGHT));
        var fixture = lockPlacedChest(helper);
        var owner = fixture.owner();
        var guest = helper.makeMockServerPlayerInLevel();
        var level = helper.getLevel();
        var pos = helper.absolutePos(CHEST);
        try {
            guest.snapTo(pos.getX() + .5, pos.getY(), pos.getZ() - 1, 0, 0);
            owner.getAbilities().instabuild = false;
            owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(LocksmithItems.blank(KeyMaterial.COPPER)));
            var menu = menuFor(owner, fixture.record(), true, false);
            require(helper, !menu.clickMenuButton(owner, LocksmithManagementMenu.LIMITED_KEY_BASE + 17)
                    && data(helper).get(fixture.record().id()).orElseThrow().equals(fixture.record()),
                    "Forged over-limit request issued a grant");
            require(helper, menu.clickMenuButton(owner, LocksmithManagementMenu.LIMITED_KEY_BASE + 2), "Issue failed");
            owner.closeContainer();
            var key = findBoundKey(owner).split(1);
            var copy = key.copy();
            key.remove(LocksmithDataComponents.KEY_USES);
            var ring = new ItemStack(LocksmithItems.KEY_RING);
            ring.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(key)));
            KeySlot.of(guest).set(ring);
            var provider = level.getBlockState(pos).getMenuProvider(level, pos);
            var initial = data(helper).get(fixture.record().id()).orElseThrow();
            owner.setItemInHand(InteractionHand.MAIN_HAND, copy.copy());
            require(helper, owner.openMenu(provider).isPresent(), "Owner failed to open");
            owner.closeContainer();
            require(helper, LocksmithAccessService.mayOpen(guest, pos) && guest.openMenu(null).isEmpty()
                    && data(helper).get(initial.id()).orElseThrow().equals(initial), "Failed open, probe or owner charged");
            require(helper, guest.openMenu(provider).isPresent() && guest.containerMenu.slots.size() == 90,
                    "Could not open double chest");
            for (int i = 0; i < 4; i++) require(helper, guest.containerMenu.stillValid(guest), "Menu closed early");
            var half = data(helper).get(initial.id()).orElseThrow();
            var used = KeyRingItem.keys(ring).getFirst();
            require(helper, half.keys().getFirst().uses().equals(new KeyUses(1, 2))
                    && used.get(LocksmithDataComponents.KEY_USES).equals(new KeyUses(1, 2))
                    && used.isBarVisible(), "Wrong double chest use count or bar");
            guest.closeContainer();
            KeySlot.of(guest).set(ItemStack.EMPTY);
            guest.setItemInHand(InteractionHand.OFF_HAND, copy);
            require(helper, guest.openMenu(provider).isPresent() && guest.containerMenu.stillValid(guest)
                    && guest.getOffhandItem().is(LocksmithItems.blank(KeyMaterial.COPPER))
                    && data(helper).get(initial.id()).orElseThrow().keys().isEmpty()
                    && !LocksmithAccessService.mayOpen(guest, pos), "Last visit did not consume shared grant");
            guest.closeContainer();
            KeySlot.of(guest).set(ring);
            require(helper, guest.openMenu(provider).isEmpty(), "Stale ring copy reopened");
        } finally {
            guest.closeContainer();
            level.getServer().getPlayerList().remove(guest);
            cleanup(helper, fixture);
        }
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void ringSpendsShortestGrantAndPreservesOtherKeys(GameTestHelper helper) {
        var fixture = createLock(helper);
        var owner = fixture.owner();
        var guest = helper.makeMockServerPlayerInLevel();
        var pos = helper.absolutePos(CHEST);
        var level = helper.getLevel();
        try {
            guest.snapTo(pos.getX() + .5, pos.getY(), pos.getZ() - 1, 0, 0);
            owner.getAbilities().instabuild = false;
            var lock = fixture.record();
            var keys = new ArrayList<ItemStack>();
            for (var metal : List.of(KeyMaterial.NETHERITE, KeyMaterial.IRON, KeyMaterial.GOLD)) {
                owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(LocksmithItems.blank(metal)));
                int button = metal == KeyMaterial.GOLD ? LocksmithManagementMenu.LIMITED_KEY_BASE + 1
                        : LocksmithManagementMenu.BIND_KEY;
                require(helper, menuFor(owner, lock, true, false).clickMenuButton(owner, button), "Issue failed");
                owner.closeContainer();
                keys.add(findBoundKey(owner).split(1));
                lock = data(helper).get(lock.id()).orElseThrow();
            }
            var ring = new ItemStack(LocksmithItems.KEY_RING);
            ring.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(keys));
            KeySlot.of(guest).set(ring);
            var provider = level.getBlockState(pos).getMenuProvider(level, pos);
            for (var role : List.of(MemberRole.BLOCKED, MemberRole.MANAGER, MemberRole.USER)) {
                var next = lock.withMembers(List.of(new MemberEntry(guest.getUUID(), "Guest", role)));
                require(helper, data(helper).replace(lock, next), "Could not change role");
                lock = next;
                boolean opened = guest.openMenu(provider).isPresent();
                require(helper, opened == (role != MemberRole.BLOCKED), "Role gate failed");
                if (role == MemberRole.USER) break;
                guest.closeContainer();
                require(helper, data(helper).get(lock.id()).orElseThrow().equals(lock), "Role charged");
            }
            var remaining = KeyRingItem.keys(ring);
            require(helper, remaining.size() == 2 && ItemStack.matches(keys.getFirst(), remaining.getFirst())
                    && ItemStack.matches(keys.get(1), remaining.get(1))
                    && countItem(guest, LocksmithItems.blank(KeyMaterial.GOLD)) == 1,
                    "Wrong ring key spent or missing blank");
            var spent = data(helper).get(lock.id()).orElseThrow();
            require(helper, data(helper).replace(spent, spent.rotateKeys()) && !guest.containerMenu.stillValid(guest),
                    "Rotation did not cancel last visit");
        } finally {
            guest.closeContainer();
            level.getServer().getPlayerList().remove(guest);
            cleanup(helper, fixture);
        }
        helper.succeed();
    }

    private static CraftingInput blankPattern(Item ingredient) {
        var item = new ItemStack(ingredient);
        var empty = ItemStack.EMPTY;
        return CraftingInput.of(3, 3, List.of(item, item, empty, empty, item, empty, empty, item, item));
    }

    private static ItemStack craft(GameTestHelper helper, CraftingInput input) {
        var level = helper.getLevel();
        return level.getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level)
                .orElseThrow().value().assemble(input);
    }

    @GameTest(maxTicks = 40)
    public void ownerCanAddOnlinePlayerWithoutCommand(GameTestHelper helper) {
        Fixture fixture = createLock(helper);
        // The menu takes the first 32 names. Do not depend on creation order among identical mocks.
        ServerPlayer candidate = makeNamedMockPlayer(helper);
        try {
            LocksmithManagementOpenData snapshot = LocksmithManagementMenuOpener.snapshot(
                    fixture.owner(), fixture.record(), true, false);
            int index = -1;
            for (int i = 0; i < snapshot.candidates().size(); i++) {
                if (snapshot.candidates().get(i).playerId().equals(candidate.getUUID())) {
                    index = i;
                    break;
                }
            }
            require(helper, index >= 0, "Online candidate was absent from management snapshot");
            LocksmithManagementMenu menu = new LocksmithManagementMenu(
                    LocksmithMenus.MANAGEMENT, 4, fixture.owner().getInventory(), snapshot);
            require(helper, menu.clickMenuButton(
                            fixture.owner(), LocksmithManagementMenu.CANDIDATE_ADD_BASE + index),
                    "Add-player button was rejected");
            LockRecord updated = data(helper).get(fixture.record().id()).orElseThrow();
            require(helper, updated.member(candidate.getUUID())
                            .map(member -> member.role() == MemberRole.USER)
                            .orElse(false),
                    "Online candidate was not persisted as a USER member");
        } finally {
            candidate.closeContainer();
            helper.getLevel().getServer().getPlayerList().remove(candidate);
            cleanup(helper, fixture);
        }
        helper.succeed();
    }

    private static Fixture createLock(GameTestHelper helper) {
        helper.setBlock(CHEST, Blocks.CHEST);
        return lockPlacedChest(helper);
    }

    private static Fixture lockPlacedChest(GameTestHelper helper) {
        ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(LocksmithItems.PADLOCK));
        require(helper, LocksmithAuthority.applyPadlock(
                        owner, helper.getLevel(), helper.absolutePos(CHEST), InteractionHand.MAIN_HAND),
                "Could not create test lock");
        LockRecord record = data(helper)
                .findAt(LockLocation.of(helper.getLevel(), helper.absolutePos(CHEST)))
                .orElseThrow();
        return new Fixture(owner, record);
    }

    private static LocksmithManagementMenu menuFor(
            ServerPlayer actor,
            LockRecord record,
            boolean owner,
            boolean manager
    ) {
        return new LocksmithManagementMenu(
                LocksmithMenus.MANAGEMENT,
                3,
                actor.getInventory(),
                LocksmithManagementMenuOpener.snapshot(actor, record, owner, manager)
        );
    }

    private static int countItem(ServerPlayer player, Item item) {
        int count = 0;
        for (ItemStack stack : player.getInventory()) {
            if (stack.is(item)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    private static ItemStack findBoundKey(ServerPlayer player) {
        for (ItemStack stack : player.getInventory()) {
            if (LocksmithItems.isBoundKey(stack)) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    private static LocksmithSavedData data(GameTestHelper helper) {
        return LocksmithSavedData.forServer(helper.getLevel().getServer());
    }

    private static void cleanup(GameTestHelper helper, Fixture fixture) {
        fixture.owner().closeContainer();
        data(helper).remove(fixture.record().id());
        helper.getLevel().getServer().getPlayerList().remove(fixture.owner());
    }

    private static void require(GameTestHelper helper, boolean condition, String message) {
        if (!condition) helper.fail(message);
    }

    private record Fixture(ServerPlayer owner, LockRecord record) { }
}
