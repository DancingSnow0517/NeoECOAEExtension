package cn.dancingsnow.neoecoae.grid.storage;

import appeng.api.config.Actionable;
import appeng.api.config.IncludeExclude;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import appeng.me.storage.DriveWatcher;
import appeng.me.storage.MEInventoryHandler;
import appeng.me.storage.NetworkStorage;
import appeng.util.prioritylist.DefaultPriorityList;
import appeng.util.prioritylist.PrecisePriorityList;
import cn.dancingsnow.neoecoae.all.NEItems;
import cn.dancingsnow.neoecoae.grid.crafting.display.terminal.TerminalInventorySnapshot;
import cn.dancingsnow.neoecoae.grid.storage.infinite.ECOInfiniteStorage;
import cn.dancingsnow.neoecoae.grid.storage.infinite.persist.ECOInfiniteStorageData;
import cn.dancingsnow.neoecoae.grid.storage.infinite.persist.SavedDataInfiniteStorageEngine;
import cn.dancingsnow.neoecoae.grid.storage.persistence.ECOCellSavedData;
import cn.dancingsnow.neoecoae.grid.storage.transfer.ECOCreativeExtractionFilter;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.sun.management.ThreadMXBean;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import cn.dancingsnow.neoecoae.grid.storage.cell.ECOStorageCell;
import cn.dancingsnow.neoecoae.grid.storage.listing.NetworkInventoryCache;
import cn.dancingsnow.neoecoae.grid.storage.listing.StorageListingDelta;

/** Real Forge/Mixin integration checks, excluded from the published mod. This is not a TPS benchmark. */
@EventBusSubscriber(modid="neoecoae")
public final class StoragePerformanceAcceptance {
    private static final IActionSource SOURCE=IActionSource.empty();
    private static final List<String> CHECKS=new ArrayList<>();
    private static final JsonArray SAMPLES=new JsonArray();
    private static volatile long consumed;
    private static final boolean OPTIMIZED=Boolean.parseBoolean(System.getProperty("neoecoae.storageAcceptanceOptimized","true"));

    @SubscribeEvent public static void started(ServerStartedEvent event) {
        if(!Boolean.getBoolean("neoecoae.storagePerformanceAcceptance"))return;
        JsonObject report=new JsonObject();
        try {
            run();report.addProperty("outcome","PASS");
        } catch(Throwable failure) {
            failure.printStackTrace();report.addProperty("outcome","FAIL");report.addProperty("failure",failure.toString());
        }
        net.minecraftforge.fml.ModList.get().getModContainerById("appliedenhancements").ifPresent(mod ->
                report.addProperty("appliedEnhancements", mod.getModInfo().getVersion().toString()));
        var mixins = new java.util.TreeSet<String>();
        for (var method : NetworkStorage.class.getDeclaredMethods()) {
            var merged = method.getDeclaredAnnotation(org.spongepowered.asm.mixin.transformer.meta.MixinMerged.class);
            if (merged != null) mixins.add(merged.mixin());
        }
        var owners = new JsonArray(); mixins.forEach(owners::add); report.add("networkMixins", owners);
        report.addProperty("java",System.getProperty("java.runtime.version"));
        report.addProperty("optimizedExpected",OPTIMIZED);
        report.addProperty("scope","real Forge registry and transformed AE2; startup method batches, not server tick percentiles");
        JsonArray checks=new JsonArray();CHECKS.forEach(checks::add);report.add("checks",checks);report.add("samples",SAMPLES);
        report.add("diagnostics",StoragePerformance.snapshot());
        try {
            Files.writeString(Path.of("storage-performance-acceptance.json"),new GsonBuilder().setPrettyPrinting().create().toJson(report));
        }catch(Exception failure){throw new RuntimeException(failure);}
        System.out.println("[STORAGE_PERFORMANCE_ACCEPTANCE] "+report.get("outcome")+" "+CHECKS.size()+" checks");
        event.getServer().halt(false);
    }

    private static void check(boolean value,String text){if(!value)throw new AssertionError(text);CHECKS.add(text);}
    private static AEKey[] keys(int count){
        var result=new ArrayList<AEKey>();
        for(var item:BuiltInRegistries.ITEM){
            if(item==Items.AIR || !BuiltInRegistries.ITEM.getKey(item).getNamespace().equals("minecraft"))continue;
            result.add(AEItemKey.of(item));if(result.size()==count)break;
        }
        if(result.size()!=count)throw new AssertionError("Key count");return result.toArray(AEKey[]::new);
    }

    private static ECOStorageCell cell(){return new ECOStorageCell(new ItemStack(NEItems.ECO_ITEM_CELL_256M.get()),()->{});}

    private static void run() throws Exception {
        check(Runtime.version().feature()==17,"matched Java 17 runtime");
        var cell=cell();AEKey[] keys=keys(300);
        for(AEKey key:keys)check(cell.insert(key,1000,Actionable.MODULATE,SOURCE)==1000,"real cell admission");
        exerciseCellCache(cell, keys);
        exerciseSubnet(cell, keys);
        var watcher=new DriveWatcher(cell,()->{});
        var network=new NetworkStorage();network.mount(0,watcher);
        check(network instanceof NetworkInventoryCache.Mounts,"NetworkStorage Mixin applied");
        check(network instanceof TerminalInventorySnapshot.Source,"terminal cache attachment applied");
        if(OPTIMIZED)check(watcher instanceof StorageListingDelta,"DriveWatcher inherits listing bridge");
        var cache=new NetworkInventoryCache(false);var published=new KeyCounter();var amounts=new Object2LongOpenHashMap<AEKey>();
        int[] full={0};
        java.util.function.BiConsumer<MEStorage,KeyCounter> listing=(storage,out)->{full[0]++;storage.getAvailableStacks(out);};
        check(cache.refresh((NetworkInventoryCache.Mounts)network,published,amounts,(key,amount)->{},listing),"initial real mount refresh");
        for(int i=0;i<20;i++){network.insert(keys[i],3,Actionable.MODULATE,SOURCE);network.extract(keys[i],1,Actionable.MODULATE,SOURCE);}
        check(cache.refresh((NetworkInventoryCache.Mounts)network,published,amounts,(key,amount)->{
            if(OPTIMIZED)for(int i=0;i<20;i++)if(published.get(keys[i])!=1002)throw new AssertionError("partial publication");
        },listing),"updated real mount refresh");
        if(OPTIMIZED)check(full[0]==1,"DriveWatcher changed twenty keys without another full listing");
        for(int i=0;i<300;i++)check(published.get(keys[i])==(i<20?1002:1000),"mounted total conserved");

        watcher.setExtractFiltering(true,true);watcher.setAllowExtraction(false);
        cache.refresh((NetworkInventoryCache.Mounts)network,published,amounts,(key,amount)->{},listing);
        check(published.isEmpty(),"extraction visibility disabled");
        watcher.setAllowExtraction(true);
        cache.refresh((NetworkInventoryCache.Mounts)network,published,amounts,(key,amount)->{},listing);
        check(published.size()==300,"visibility reenabled without losing quantities");
        var filter=new KeyCounter();filter.set(keys[0],1);watcher.setPartitionList(new PrecisePriorityList(filter));
        cache.refresh((NetworkInventoryCache.Mounts)network,published,amounts,(key,amount)->{},listing);
        check(published.size()==1&&published.get(keys[0])==1002,"nonempty filter respected");
        filter.clear();filter.set(keys[1],1);
        cache.refresh((NetworkInventoryCache.Mounts)network,published,amounts,(key,amount)->{},listing);
        check(published.size()==1&&published.get(keys[1])==1002,"in-place partition mutation conservatively relisted");
        watcher.setWhitelist(IncludeExclude.BLACKLIST);
        cache.refresh((NetworkInventoryCache.Mounts)network,published,amounts,(key,amount)->{},listing);
        check(published.size()==299&&published.get(keys[1])==0,"blacklist change respected");
        watcher.setPartitionList(DefaultPriorityList.INSTANCE);watcher.setWhitelist(IncludeExclude.WHITELIST);
        watcher.setExtractFiltering(false,false);

        var old=TerminalInventorySnapshot.sample(network,1000,false,network::getAvailableStacks);
        check(old==TerminalInventorySnapshot.sample(network,1000,false,network::getAvailableStacks),"two viewers share a sample");
        long before=old.inventory().get(keys[0]);network.insert(keys[0],7,Actionable.MODULATE,SOURCE);
        var fresh=TerminalInventorySnapshot.sample(network,1001,false,network::getAvailableStacks);
        check(fresh.inventory().get(keys[0])==before+7&&old.inventory().get(keys[0])==before,"previous reader snapshot remains immutable");
        check(network.extract(keys[0],1,Actionable.SIMULATE,SOURCE)==1,"real simulate result");
        check(cell.getAvailableStacks().get(keys[0])==before+7,"simulate leaves authority unchanged");
        long taken=ECOCreativeExtractionFilter.extract(network,keys[0],5,SOURCE);
        check(taken==5&&cell.getAvailableStacks().get(keys[0])==before+2,"filtered native network debit conserved");

        var second=cell();second.insert(keys[0],11,Actionable.MODULATE,SOURCE);network.mount(10,second);
        network.insert(keys[0],1,Actionable.MODULATE,SOURCE);
        check(second.getAvailableStacks().get(keys[0])==12,"official insertion priority unchanged");
        cache.refresh((NetworkInventoryCache.Mounts)network,published,amounts,(key,amount)->{},listing);
        check(published.get(keys[0])==cell.getAvailableStacks().get(keys[0])+12,"two mounts conserve their shared key");
        network.unmount(second);
        check(cell.storageData().flush(),"real checkpoint completed");
        var reloaded=ECOCellSavedData.load(NbtIo.readCompressed(cell.storageData().dataFile().toFile()).getCompound("data"),cell.storageData().id());
        check(reloaded.amounts().visible(keys[0])==cell.getAvailableStacks().get(keys[0]),"real saved cell reload conserved");

        measure("real-drive-300-20",network,300,20,keys);
        var data=ECOInfiniteStorageData.createNew();var engine=new SavedDataInfiniteStorageEngine(data);
        var domain=new ECOInfiniteStorage(engine,Component.empty(),()->true);AEKey[] domainKeys=keys(1000);
        for(AEKey key:domainKeys)domain.insert(key,1000,Actionable.MODULATE,SOURCE);
        var domainNetwork=new NetworkStorage();domainNetwork.mount(0,domain);
        measure("real-domain-1000-20",domainNetwork,1000,20,domainKeys);
    }

    private static void exerciseCellCache(ECOStorageCell cell, AEKey[] keys) {
        var stack = new ItemStack(NEItems.ECO_ITEM_CELL_256M.get());
        var sealable = new ECOStorageCell(stack, () -> {});
        sealable.insert(keys[0], 7, Actionable.MODULATE, SOURCE);
        check(sealable.getAvailableStacks().get(keys[0]) == 7, "ordinary cell listing primed");
        cn.dancingsnow.neoecoae.grid.storage.infinite.ECOInfiniteStorageMember.markMember(stack, java.util.UUID.randomUUID());
        var migration = new KeyCounter(); sealable.getMigrationStacks(migration);
        check(sealable.getAvailableStacks().isEmpty() && migration.get(keys[0]) == 7, "sealed cell hidden, migration still authoritative");
        cn.dancingsnow.neoecoae.grid.storage.infinite.ECOInfiniteStorageMember.clearMember(stack);
        check(sealable.getAvailableStacks().get(keys[0]) == 7, "unsealed cell visible immediately");
        paired("cell-300-idle", () -> {
            var dst = new KeyCounter(); cell.getMigrationStacks(dst); consumed += dst.get(keys[0]);
        }, () -> { var dst = new KeyCounter(); cell.getAvailableStacks(dst); consumed += dst.get(keys[0]); }, n -> {});
        var variants = cell(); AEKey first = null;
        for (int i = 0; i < 300; i++) {
            var item = new ItemStack(Items.PAPER); item.getOrCreateTag().putInt("subnetVariant", i);
            AEKey key = AEItemKey.of(item);
            if (i == 0) first = key;
            if (variants.insert(key, 5, Actionable.MODULATE, SOURCE) != 5) throw new AssertionError("variant admission");
        }
        AEKey key = first;
        paired("cell-300-nbt-variants", () -> {
            var dst = new KeyCounter(); variants.getMigrationStacks(dst); consumed += dst.get(key);
        }, () -> { var dst = new KeyCounter(); variants.getAvailableStacks(dst); consumed += dst.get(key); }, n -> {});
        var retained = variants.getAvailableStacks(); retained.set(key, 15);
        variants.extract(key,5,Actionable.MODULATE,SOURCE);
        check(variants.getAvailableStacks().get(key)==0 && retained.get(key)==15,"grouped cache deletion and returned copy are isolated");
        variants.insert(key,7,Actionable.MODULATE,SOURCE);
        check(variants.getAvailableStacks().get(key)==7,"grouped cache same-tick reinsert");
    }

    private static MEInventoryHandler bus(NetworkStorage child) throws ReflectiveOperationException {
        var ctor = Class.forName("appeng.parts.storagebus.StorageBusPart$StorageBusInventory").getDeclaredConstructor(MEStorage.class);
        ctor.setAccessible(true);
        return (MEInventoryHandler) ctor.newInstance(child);
    }

    private static void exerciseSubnet(ECOStorageCell cell, AEKey[] keys) throws Exception {
        var root = new NetworkStorage(); var branch = new NetworkStorage(); var leaf = new NetworkStorage();
        var outer = bus(branch); var inner = bus(leaf);
        root.mount(0, outer); branch.mount(0, inner); leaf.mount(0, cell);
        long[] external = {9}; int[] externalReads = {0};
        MEStorage opaque = new MEStorage() {
            @Override public void getAvailableStacks(KeyCounter out) { externalReads[0]++; out.add(keys[1], external[0]); }
            @Override public Component getDescription() { return Component.empty(); }
        };
        leaf.mount(0, opaque);
        var cache = new NetworkInventoryCache(false); var out = new KeyCounter(); var amounts = new Object2LongOpenHashMap<AEKey>();
        Runnable refresh = () -> { if (!cache.refresh((NetworkInventoryCache.Mounts) root, out, amounts, (key, n) -> {})) throw new AssertionError("unlocked root"); };
        java.util.function.Consumer<String> compare = label -> {
            refresh.run(); var expected = new KeyCounter(); outer.getAvailableStacks(expected);
            boolean same = out.size() == expected.size();
            for (var entry : expected) same &= out.get(entry.getKey()) == entry.getLongValue();
            check(same, label);
        };
        compare.accept("nested native bus enumeration");
        var detached = cell.getAvailableStacks(); detached.set(keys[0], 99);
        var prefix = new KeyCounter(); prefix.set(keys[0], -23); prefix.set(keys[1], Long.MAX_VALUE);
        cell.getAvailableStacks(prefix);
        check(prefix.get(keys[0]) == 1000 && prefix.get(keys[1]) == Long.MAX_VALUE, "private cell cache preserves nonpositive and saturated destinations");
        cell.extract(keys[0],1000,Actionable.MODULATE,SOURCE); external[0]=23;
        compare.accept("same-tick cell deletion and unversioned external change");
        cell.insert(keys[0],1000,Actionable.MODULATE,SOURCE);
        compare.accept("same-tick cell addition");
        var filter = new KeyCounter(); filter.add(keys[0],1);
        inner.setPartitionList(new PrecisePriorityList(filter)); inner.setExtractFiltering(true,true);
        compare.accept("nested whitelist"); filter.add(keys[1],1); compare.accept("in-place partition mutation");
        inner.setWhitelist(IncludeExclude.BLACKLIST); compare.accept("nested blacklist");
        inner.setAllowExtraction(false); int previousReads = externalReads[0]; compare.accept("hidden inventory");
        check(externalReads[0] == previousReads, "denied filtered bus does not query its delegate"); inner.setAllowExtraction(true);
        inner.setPartitionList(DefaultPriorityList.INSTANCE); inner.setWhitelist(IncludeExclude.WHITELIST); inner.setExtractFiltering(false,false);
        var cycle = bus(root); leaf.mount(0, cycle); compare.accept("A to B to C to A excludes active ancestors");
        leaf.unmount(cycle); compare.accept("detached cycle");
        leaf.mount(1, opaque); compare.accept("duplicate mounts count twice"); leaf.unmount(opaque); leaf.mount(0, opaque);
        external[0]=Long.MAX_VALUE; compare.accept("saturated downstream projection follows native decorators");
        external[0]=0; compare.accept("native fallback to finite deltas");
        var creativeStack=appeng.core.definitions.AEItems.ITEM_CELL_CREATIVE.stack();
        appeng.items.contents.CellConfig.create(creativeStack).setStack(0,new appeng.api.stacks.GenericStack(keys[2],1));
        var creative=appeng.api.storage.StorageCells.getCellInventory(creativeStack,null);
        var creativeDrive=new DriveWatcher(creative,()->{}); leaf.mount(0,creativeDrive);
        compare.accept("real AE2 creative cell uses native add-on projection");
        var applied = net.minecraftforge.fml.ModList.get().getModContainerById("appliedenhancements");
        if (applied.isPresent()) {
            var bypass = (net.minecraftforge.common.ForgeConfigSpec.BooleanValue) Class.forName("com.appliedenhancements.Config")
                    .getField("ENABLE_INFINITE_STORAGE_LIMIT_BYPASS").get(null);
            if (applied.get().getModInfo().getVersion().toString().equals("1.2.1-forge")) {
                exerciseScopedProjection(leaf, keys[2], bypass, compare);
            } else if (bypass.get()) {
                check(leaf.getAvailableStacks().get(keys[2]) == Long.MAX_VALUE, "actual infinite display sentinel enabled");
            }
        }
        leaf.unmount(creativeDrive); compare.accept("infinite mount removal invalidates projection");
        var swap=outer.getClass().getDeclaredMethod("setDelegate", MEStorage.class); swap.setAccessible(true);
        swap.invoke(outer,new NetworkStorage()); compare.accept("replaced empty delegate"); swap.invoke(outer,branch);
        compare.accept("reconnected delegate");
        cn.dancingsnow.neoecoae.grid.crafting.display.terminal.ExactAmountCollector.begin();
        try { check(!cache.refresh((NetworkInventoryCache.Mounts)root,out,amounts,(k,n)->{}), "exact collector keeps native listing"); }
        finally { cn.dancingsnow.neoecoae.grid.crafting.display.terminal.ExactAmountCollector.abort(); }
        check(cn.dancingsnow.neoecoae.grid.storage.transfer.StorageBusTransferFilter.transfer(true, () -> {
            var hidden=new KeyCounter(); outer.getAvailableStacks(hidden); return hidden.isEmpty() ? 1 : 0;
        })==1,"bus excluded during transfer"); compare.accept("unscoped enumeration restored");
        check(subnetDeltaHits() > 0, "nested delta path used, not just correct fallback");
        // Timings are paired on this same real graph. Both sides read the same logical stock.
        var nativeCache=new NetworkInventoryCache(false); var nativeOut=new KeyCounter(); var nativeAmounts=new Object2LongOpenHashMap<AEKey>();
        Runnable full=()->nativeCache.refresh((NetworkInventoryCache.Mounts)root,nativeOut,nativeAmounts,(k,n)->{},MEStorage::getAvailableStacks);
        Runnable baseline = () -> { full.run(); consumed += nativeOut.get(keys[0]); };
        Runnable incremental = () -> { refresh.run(); consumed += out.get(keys[0]); };
        paired("two-buses-idle", baseline, incremental, n -> {});
        paired("two-buses-one-key", baseline, incremental, n -> {
            if ((n & 1) == 0) cell.insert(keys[0], 1, Actionable.MODULATE, SOURCE);
            else cell.extract(keys[0], 1, Actionable.MODULATE, SOURCE);
        });
    }

    private static long subnetDeltaHits() {
        return StoragePerformance.snapshot().getAsJsonObject("counters").getAsJsonObject("CACHE_SUBNET_DELTA").get("total").getAsLong();
    }

    private static void exerciseScopedProjection(NetworkStorage leaf, AEKey creativeKey,
            net.minecraftforge.common.ForgeConfigSpec.BooleanValue bypass, java.util.function.Consumer<String> compare) throws Exception {
        var scope = Class.forName("com.appliedenhancements.config.PlannerIntegration$PlanningScope").getConstructor(boolean.class);
        var finiteKey = AEItemKey.of(NEItems.ECO_ITEM_CELL_256M.get()); // distinct from the vanilla keys in the real cell
        var finite = new MEStorage() {
            @Override public void getAvailableStacks(KeyCounter out) { out.add(finiteKey, Long.MAX_VALUE); }
            @Override public Component getDescription() { return Component.empty(); }
        };
        boolean initialBypass = bypass.get();
        boolean global = (boolean) Class.forName("com.appliedenhancements.api.AelisPlannerControlApi").getMethod("isEnabled").invoke(null);
        java.util.function.BiConsumer<String, Boolean> verify = (mode, projected) -> {
            var nativeStock = leaf.getAvailableStacks();
            check((nativeStock.get(creativeKey) == Long.MAX_VALUE) == projected
                    && nativeStock.get(finiteKey) == (projected ? Long.MAX_VALUE - 1 : Long.MAX_VALUE),
                    mode + ": native infinite and finite limits");
            compare.accept(mode + ": warm subnet equals native listing");
            if (!projected) {
                long hits = subnetDeltaHits();
                compare.accept(mode + ": repeat ordinary read");
                check(subnetDeltaHits() > hits, mode + ": saturated ordinary subnet stays incremental");
            }
        };
        leaf.mount(0, finite);
        try {
            // Same stock, mounts and parent cache. Leave a scope that disagrees with the global
            // switch, then read again without a scope to check that the original view returns.
            for (boolean option : new boolean[]{initialBypass, !initialBypass}) {
                bypass.set(option);
                for (boolean admitted : new boolean[]{global, !global}) {
                    try (var ignored = (AutoCloseable) scope.newInstance(admitted)) {
                        verify.accept("1.2.1 planner=" + admitted + " infinite=" + option, admitted && option);
                    }
                }
                verify.accept("1.2.1 ambient planner=" + global + " infinite=" + option, global && option);
            }
        } finally {
            bypass.set(initialBypass);
            leaf.unmount(finite);
        }
        compare.accept("1.2.1 ambient planner mode restored");
    }

    /** Alternating warm batches on the same storage and mutation trace. These are not MSPT samples. */
    private static void paired(String name, Runnable baseline, Runnable optimized, java.util.function.IntConsumer mutate) {
        int cycles = 200;
        long[][] times = new long[2][5];
        for (int round = -3; round < 5; round++) for (int half = 0; half < 2; half++) {
            int variant = (round + 4 + half) % 2;
            Runnable read = variant == 0 ? baseline : optimized;
            long start = System.nanoTime();
            for (int n = 0; n < cycles; n++) { mutate.accept(n); read.run(); }
            if (round >= 0) times[variant][round] = System.nanoTime() - start;
        }
        var row = new JsonObject(); row.addProperty("name", name); row.addProperty("cycles", cycles);
        for (int v = 0; v < 2; v++) {
            var values = new JsonArray(); for (long ns : times[v]) values.add(ns);
            row.add(v == 0 ? "nativeNs" : "incrementalNs", values);
        }
        SAMPLES.add(row);
    }

    private static void measure(String name,NetworkStorage network,int n,int k,AEKey[] keys){
        var cache=new NetworkInventoryCache(false);var out=new KeyCounter();var amounts=new Object2LongOpenHashMap<AEKey>();
        ThreadMXBean mx=(ThreadMXBean)ManagementFactory.getThreadMXBean();mx.setThreadAllocatedMemoryEnabled(true);
        long[] elapsed=new long[5],allocated=new long[5];
        for(int round=-3;round<5;round++) {
            long bytes=mx.getThreadAllocatedBytes(Thread.currentThread().getId()),start=System.nanoTime(),sum=0;
            for(int cycle=0;cycle<500;cycle++){
                for(int i=0;i<k;i++){sum+=network.insert(keys[i],2,Actionable.MODULATE,SOURCE);sum+=network.extract(keys[i],1,Actionable.MODULATE,SOURCE);}
                cache.refresh((NetworkInventoryCache.Mounts)network,out,amounts,(key,amount)->{});sum+=out.get(keys[0]);
            }
            consumed=sum;
            if(round>=0){elapsed[round]=System.nanoTime()-start;allocated[round]=mx.getThreadAllocatedBytes(Thread.currentThread().getId())-bytes;}
        }
        JsonObject row=new JsonObject();row.addProperty("name",name);row.addProperty("n",n);row.addProperty("k",k);row.addProperty("cycles",500);
        JsonArray times=new JsonArray(),bytes=new JsonArray();for(long value:elapsed)times.add(value);for(long value:allocated)bytes.add(value);
        row.add("elapsedNs",times);row.add("allocatedBytes",bytes);SAMPLES.add(row);
    }
}
