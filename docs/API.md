# NeoECOAE API integration guide

[简体中文](API_ZH_CN.md) · [API sources](../src/main/java/cn/dancingsnow/neoecoae/api) · [Release notes](releases/20.5.2.md)

For addon authors targeting **Minecraft 1.20.1 / Forge / Java 17**. Organization follows 1.21.1 main at `6dfbee3a`; signatures, examples and limitations are checked against this branch. The mod version is `mod_version` in [gradle.properties](../gradle.properties); dependencies are defined in [build.gradle](../build.gradle) and [mods.toml](../src/main/resources/META-INF/mods.toml). Use documentation from the same revision as the target JAR.

## Dependencies and compatibility

The API ships in the full mod JAR, without a separate `-api` artifact. This branch configures no Maven publishing destination. In an addon already configured for Forge 47, AE2 15 and Java 17, reference a local JAR. This build uses Forge 47.4.28, AE2 15.4.11, LDLib 1.0.52.a and GuideME 20.1.15; these are build versions. See `mods.toml` for accepted ranges.

```groovy
dependencies {
    modCompileOnly files("libs/neoecoae-20.5.2.jar")
    // For this project's Legacy ModDevGradle setup; adapt for other build plugins.
    modRuntimeOnly files("libs/neoecoae-20.5.2.jar")
}
```

Replace the version with the tested artifact. `modCompileOnly/modRuntimeOnly` are this project's Legacy ModDevGradle mod dependency configurations; other build plugins require their corresponding remapping setup. Omit the runtime dependency if the mod is supplied another way. Do not bundle another copy of NeoECOAE into the addon. Declare the dependency in your addon's `META-INF/mods.toml`:

```toml
[[dependencies.examplemod]]
modId = "neoecoae"
mandatory = true
versionRange = "[20.5.2]"
ordering = "AFTER"
side = "BOTH"
```

Replace `examplemod` and the version range. Optional integrations use `mandatory = false` and isolate ECO references in classes loaded only after checking that the mod is present. Optional metadata alone does not prevent Java linkage errors. See [LICENSE](../LICENSE).

`ECOAddonApi.VERSION` and `supports(feature)` describe the available addon contracts. Use the signatures for this Forge branch and pin the tested version; 1.21.1 JARs are not interchangeable.

[ECOPlanningService](../src/main/java/cn/dancingsnow/neoecoae/grid/crafting/planner/ECOPlanningService.java) is the public planning boundary used here, but lives in an implementation package; pin the mod version. Solvers, Workers, CPU mutable internals and persistence engines are not addon extension points. Deprecated `api.me.ECOCraftingCPU`, `ECOCraftingCPULogic` and `ExecutingCraftingJob` preserve existing binary/Mixin targets; do not construct or subclass them for new integrations.

## Entry points

| Need | Entry points |
| --- | --- |
| Planning and grid settings | [ECOPlanningService](../src/main/java/cn/dancingsnow/neoecoae/grid/crafting/planner/ECOPlanningService.java), [ECOPlannerRequester](../src/main/java/cn/dancingsnow/neoecoae/api/me/planning/ECOPlannerRequester.java), [ECOCraftingNetworkSettings](../src/main/java/cn/dancingsnow/neoecoae/api/me/network/ECOCraftingNetworkSettings.java) |
| Exact parent orders | [ECOBigOrderRequest](../src/main/java/cn/dancingsnow/neoecoae/api/me/bigorder/ECOBigOrderRequest.java), [ECOBigOrderAdmission](../src/main/java/cn/dancingsnow/neoecoae/api/me/bigorder/ECOBigOrderAdmission.java) |
| Events, attachments, dispatch policies | [ECOCraftingLifecycle](../src/main/java/cn/dancingsnow/neoecoae/api/me/lifecycle/ECOCraftingLifecycle.java), [ECOCraftingJobAttachmentRegistry](../src/main/java/cn/dancingsnow/neoecoae/api/me/attachment/ECOCraftingJobAttachmentRegistry.java), [ECOCraftingDispatchPolicyRegistry](../src/main/java/cn/dancingsnow/neoecoae/api/me/dispatch/ECOCraftingDispatchPolicyRegistry.java) |
| Parallel and FastPath providers | [ECOParallelCraftingProvider](../src/main/java/cn/dancingsnow/neoecoae/api/me/provider/ECOParallelCraftingProvider.java), [ECOFastPathDispatchProvider](../src/main/java/cn/dancingsnow/neoecoae/api/me/provider/ECOFastPathDispatchProvider.java), [ECOFastPathFacade](../src/main/java/cn/dancingsnow/neoecoae/api/me/ECOFastPathFacade.java) |
| Output, virtual completion, progress | [ECOCraftingOutputClaimSink](../src/main/java/cn/dancingsnow/neoecoae/api/me/output/ECOCraftingOutputClaimSink.java), [ECOVirtualCraftingCompletionSink](../src/main/java/cn/dancingsnow/neoecoae/api/me/completion/ECOVirtualCraftingCompletionSink.java), [ECOCraftingProgressView](../src/main/java/cn/dancingsnow/neoecoae/api/me/progress/ECOCraftingProgressView.java) |
| Pattern semantics, optimization, insertion | [ECOPatternSemanticsRegistry](../src/main/java/cn/dancingsnow/neoecoae/api/me/pattern/ECOPatternSemanticsRegistry.java), [ECOExecutionOptimizationRegistry](../src/main/java/cn/dancingsnow/neoecoae/api/me/pattern/ECOExecutionOptimizationRegistry.java), [IECOPatternStorageService](../src/main/java/cn/dancingsnow/neoecoae/api/IECOPatternStorageService.java) |
| Cells, slots, exact insertion | [ECOStorageCells](../src/main/java/cn/dancingsnow/neoecoae/api/storage/ECOStorageCells.java), [ICellHost](../src/main/java/cn/dancingsnow/neoecoae/api/storage/ICellHost.java), [ECOBigIntegerStorage](../src/main/java/cn/dancingsnow/neoecoae/api/storage/ECOBigIntegerStorage.java) |
| Workstation recipes and fixed modules | [Workstation recipes and modules](#workstation-recipes-and-modules) |
| Host panel appearance | [IECOTier](../src/main/java/cn/dancingsnow/neoecoae/api/IECOTier.java), [IHostPanelTextureProvider](../src/main/java/cn/dancingsnow/neoecoae/api/IHostPanelTextureProvider.java); [panels and models](#panels-and-models) |

## Crafting fluid hatches

[ECOFluidInputHatchBlockEntity](../src/main/java/cn/dancingsnow/neoecoae/blocks/entity/crafting/ECOFluidInputHatchBlockEntity.java) and [ECOFluidOutputHatchBlockEntity](../src/main/java/cn/dancingsnow/neoecoae/blocks/entity/crafting/ECOFluidOutputHatchBlockEntity.java) expose `public FluidTank getFluidTankHandler()`, returning Forge's `net.minecraftforge.fluids.capability.templates.FluidTank`. The input hatch also exposes `public long getStoredFluidAmount()` in mB.

Both hatches use an int-sized 16,000 mB tank. The long return type does not imply storage beyond int capacity. Their `tank` fields remain `FluidTank`; this branch has no 1.21.1 `LongFluidTank` or dual-field descriptor compatibility layer. New addons should use the getter and never replace the tank reference.

For ordinary pipe integration, query `blockEntity.getCapability(ForgeCapabilities.FLUID_HANDLER, side)` and respect the `LazyOptional` invalidation lifecycle. The output capability is drain-only; do not bypass this restriction through the getter. Handler operations follow the server-thread, simulation/execution and accepted-quantity rules below.

## Threads, registration and ownership

Begin planning on the owning server thread: it captures grid inventory before handing work to the executor. Submission, provider acceptance, storage mutations and output claims also run on that thread. The caller checks player/machine access before calculation and again before submission; these low-level APIs do not authenticate callers.

Poll `Future.isDone()` from a later tick before calling `get()`. Clear the stored request reference before consuming it so a plan can be submitted only once. Cancel requests when their menu, machine or grid disappears. Handle cancellation, `ExecutionException`, interruption and executor `RejectedExecutionException`. Never block a server tick waiting for a result.

Register once during initialization, using stable addon IDs. Process-wide registrations survive world changes; retain listener/policy instances for removal. Description and preparation callbacks are read-only. Pattern semantic callbacks may run on planning threads and must not access mutable world state or move resources. Register client models before baking; keep client-only classes out of common initialization.

Quantities use the corresponding AEKey's units. Simulation changes no resources. Transfer ownership only for the returned accepted amount, retaining rejected resources; requested amounts, previews and progress displays are not receipts.

## Planning and submission

Add-ons can pass an already calculated plan to `ECOCraftingGraphPlan`. The requested amount, stock, shortages and firing counts use `BigInteger`; each `Step` lists inputs and outputs **per firing**. `snapshot()` only builds a read-only display snapshot; it does not plan, reserve or submit. On the client, call `ECOCraftingGraphClient.open(parent, snapshot, plannerLabel)` to open the ECO tree and label its main view. It returns `false` for an undisplayable snapshot so the caller can retain its fallback. Standalone screens must arrange their own transport; the built-in Thunderbolt confirmation integration reuses ECO's revisioned report synchronization.

The graph's pattern inspector reads per-craft relationships from `PatternNode`. `CYCLE_INTERNAL` edges identify their pattern through `viaPatternId()` when known. A value of `-1` leaves only component-level attribution. Provider positions describe the network at snapshot time. Pure `ECOCraftingGraphPlan.Step` data carries no provider identity. Use matching graph codecs on both ends. The persistent reader accepts versions 1–4.

This helper demonstrates explicit ECO planning, execution-contract checks and exact parent-order submission. The caller supplies permission checks, request lifecycle management and CPU selection.

```java
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.*;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import cn.dancingsnow.neoecoae.api.me.bigorder.ECOBigOrderRequest;
import cn.dancingsnow.neoecoae.api.me.diagnostics.ECOCraftingPlanDiagnostics;
import cn.dancingsnow.neoecoae.api.me.network.ECOCraftingNetworkSettings;
import cn.dancingsnow.neoecoae.api.me.planning.*;
import cn.dancingsnow.neoecoae.grid.crafting.planner.ECOPlanningService;
import cn.dancingsnow.neoecoae.grid.crafting.planner.result.PlanningStatus;
import net.minecraft.server.level.ServerLevel;
import java.math.BigInteger;
import java.util.Objects;
import java.util.concurrent.Future;

public final class EcoApiExample {
    public static Future<ICraftingPlan> begin(ServerLevel level, IGrid grid,
            IActionSource source, AEKey goal, long amount) {
        if (!level.getServer().isSameThread()) {
            throw new IllegalStateException("Server thread required");
        }
        if (amount <= 0) throw new IllegalArgumentException("Positive amount required");
        var settings = ECOCraftingNetworkSettings.of(grid);
        if (settings == null || !settings.neoecoae$isFastPlannerEnabled()
                || !settings.neoecoae$hasComputationHost(source)) {
            throw new IllegalStateException("No eligible ECO computation host");
        }
        return ECOPlanningService.begin(level, grid, source, goal, amount,
            CalculationStrategy.REPORT_MISSING_ITEMS, ECOPlannerOptions.from(settings));
    }

    // Call once on the server thread after the Future completes and access is rechecked.
    public static ICraftingSubmitResult submit(IGrid grid, IActionSource source,
            ICraftingRequester requester, ICraftingCPU target, ICraftingPlan plan) {
        var result = plan instanceof ECOCraftingPlanDiagnostics bridge
            ? bridge.neoecoae$getPlanningResult() : null;
        if (result == null) result = ECOPlanningResultRegistry.find(plan);
        if (result == null || plan.simulation() || result.status() != PlanningStatus.SUCCESS) {
            throw new IllegalArgumentException("An executable ECO plan is required");
        }
        var contract = ECOPlanningResultRegistry.resolveContract(plan, result);
        if (contract == null || !contract.executable()) {
            throw new IllegalArgumentException("Missing execution contract");
        }
        return ECOPlanningResultRegistry.withSubmissionAlias(plan, result,
            () -> grid.getCraftingService().submitJob(plan, requester, target, false, source));
    }

    // ecoTarget must be an eligible ECO CPU or its idle ECO placeholder.
    public static ICraftingSubmitResult submitBigOrder(IGrid grid, IActionSource source,
            ICraftingRequester requester, ICraftingCPU ecoTarget, AEKey goal,
            BigInteger amount, ECOPlannerOptions options) {
        Objects.requireNonNull(ecoTarget, "Select an ECO CPU");
        return new ECOBigOrderRequest(goal, amount, false, options).submit(
            carrier -> grid.getCraftingService().submitJob(
                carrier, requester, ecoTarget, false, source));
    }
}
```

Consume a completed Future from a server tick, call `submit` once, then check `ICraftingSubmitResult.successful()`. Inventory, capacity and topology can change after the snapshot. For ordinary submission, a null `target` allows CPU selection and a null `requester` creates an independent job.

`ECOPlanningService.begin` bypasses AE2's calculation service entry. To keep the normal service chain, wrap an `ICraftingSimulationRequester` with `new ECOPlannerRequester(originalRequester, options)` and call `beginCraftingCalculation`. ECO does not cancel or replace a Future returned earlier by another planner. Enabling the grid switch alone does not redirect every unmarked third-party request.

| Option | Contract |
| --- | --- |
| `cyclePlanningEnabled` | After reserving startup seeds, try to satisfy intermediate demand from stock. A verified acyclic plan marks structural cycles as `NOT_REQUIRED`. Otherwise, use the cycle solver. The final order always requests additional production. |
| `ignorePatternSubstitutions` | Legacy API name for default planning, enabled by default (true); false selects the UI Deep Planning Mode. Default planning has no extra mode label: one producer per material, no route retries, substitutions or remainder reuse; physical byproducts are credited, secondary-only producers are filled once from selected patterns, and acyclic materials allow at most one supplemental expansion. Enabled cycles use the fixed-route cycle solver; disabled cycles require captured stock and verified output allocations. Marked processing inputs match by item ID without switching to full planning |
| `fuzzyPlanningItemIds` | Ignore NBT for selected items during planning; actual inputs must still pass pattern validation |
| `planningLogEnabled` | Legacy compatibility field; logging uses the global Calculating debug configuration |

`ECOPlannerOptions.from(settings)` captures current options. `from(null)` enables lite crafting, disables cycle planning, and uses an empty fuzzy set. Mutating shared grid settings requires authorization. Check source-specific eligibility with `neoecoae$hasComputationHost(source)`.

Crafting and computation hosts use these static methods on `ECOCraftingNetworkSettings`. Pass the current grid on each call. A null grid or a crafting service without ECO settings triggers the fallback.

| Method | Behavior |
| --- | --- |
| `liteCraftingMode(grid, localValue)` | Reads the shared mode, falling back to the host's saved value. The Deep Planning switch is on when this returns `false`. |
| `substitutionPatternCount(grid)` | Returns the number of distinct patterns with substitutions, or zero if settings are unavailable. |
| `tryToggleLiteCraftingMode(grid)` | Check interaction permissions first. Returns `true` when the grid handled the toggle, regardless of the resulting mode. Only toggle the host's local value if this returns `false`. |

Both host types persist `liteCraftingMode`. The first host to join an uninitialized grid supplies its saved value. Later hosts adopt the grid's current mode. A grid toggle updates both host types across all logical channels.

`REPORT_MISSING_ITEMS` retains the original request and shortage report. `CRAFT_LESS` may return a smaller amount; read `plan.finalOutput().amount()`. A non-null plan can be a simulation report. Read status, `exactMissingItems()`, `theoreticalBytes()` and `trace().diagnostics()` through [ECOCraftingPlanDiagnostics](../src/main/java/cn/dancingsnow/neoecoae/api/me/diagnostics/ECOCraftingPlanDiagnostics.java) or [ECOPlanningResultRegistry.find](../src/main/java/cn/dancingsnow/neoecoae/api/me/planning/ECOPlanningResultRegistry.java); verify `resolveContract(...).executable()` before submission. Do not assume every plan provides stage `executionPlan()` metadata.

`withSubmissionAlias` binds metadata only during a synchronous submission callback. Keep execution identity intact; do not copy or scale task vectors to reuse another plan's metadata. The registry is bounded and expiring, not persistent storage.

### Exact parent orders

`ECOBigOrderRequest` accepts positive `BigInteger` totals, currently limited to 1024 decimal digits. The helper's explicit target must be an eligible ECO CPU or its advertised idle ECO placeholder; ordinary AE2 CPUs cannot interpret the parent carrier.

`request.submit(callback)` binds the request to that exact carrier object for the synchronous callback. Do not submit a separately obtained `carrier()` later, copy the carrier or run the callback asynchronously. Its long output is a bounded projection. `fromPlanningResult` reads a long plan projection; construct the request directly for totals exceeding long.

The parent plans bounded child segments against fresh inventory. [ECOBigOrderPlanner.begin](../src/main/java/cn/dancingsnow/neoecoae/grid/crafting/planner/ECOBigOrderPlanner.java) probes one segment without creating a parent. [ECOBigOrderAdmission.allows](../src/main/java/cn/dancingsnow/neoecoae/api/me/bigorder/ECOBigOrderAdmission.java) checks diagnostic/forced admission; forced mode creates no materials and does not accept unknown or unsupported routes. Read exact parent state through `ECOCraftingProgressView.bigOrder()`.

The confirmation menu's full exact-plan submission and the segmented parent API have distinct contracts. Do not construct parent orders from internal menu adapters.

## Job events, attachments and policies

| Capability | Registration and contract |
| --- | --- |
| Lifecycle | `ECOCraftingLifecycle.register(listener)`; remove that instance with `unregister`. Callbacks: `onJobStarted`, `onPatternDispatched`, `onJobFinished` |
| Persistent attachments | `ECOCraftingJobAttachmentRegistry.register(id, factory)`; implement [ECOCraftingJobAttachment](../src/main/java/cn/dancingsnow/neoecoae/api/me/attachment/ECOCraftingJobAttachment.java) `id()`, `save()`, `load(CompoundTag)` and `clear(result)`, with an independent instance per job |
| Dispatch policy | `ECOCraftingDispatchPolicyRegistry.register(policy)`; implement `mayTick(cpu)` and `isProviderAvailable(cpu, provider)`; unregister the same instance |

A dispatch event reports provider acceptance, not completion. Read exact counts with `exactDispatchedCrafts()`. Listener exceptions are isolated; observers must not debit inputs, dispatch again or mutate the job.

Attachment IDs must be unique and match the returned object's ID. ECO owns save/load/clear. Unbound historical data is retained for recovery; a factory failure does not authorize discarding job resources.

Every policy must allow the operation. Default provider availability checks `isBusy()`; policy exceptions reject the operation. Pausing does not change ownership of an accepted batch.

## Providers and FastPath

Ordinary providers implement AE2 `ICraftingProvider`. For atomic parallel acceptance, implement `ECOParallelCraftingProvider`:

- `eco$getAvailableParallelSlots()` returns current free capacity.
- `eco$pushPatternBatch(pattern, inputTotal, craftCount, jobId)` receives the complete batch total; `jobId` may be null.
- Return true only after accepting all inputs. False guarantees unchanged inputs, never partial acceptance.

Adapt external classes with [ECOParallelCraftingProviders.register(providerClass, adapter)](../src/main/java/cn/dancingsnow/neoecoae/api/me/provider/ECOParallelCraftingProviders.java). Return the capability or null. Query live capacity; overlapping adapter types have no priority guarantee.

FastPath uses the separate `ECOFastPathDispatchProvider`:

| Phase/data | Contract |
| --- | --- |
| `eco$prepareFastPath(context)` | Read-only probe; null for unsupported, otherwise positive long capacity and commit callback |
| `ECOBatchDispatchContext.inputs()` | Inputs for one execution |
| `Batch.inputTotal/outputTotal/remainingTotal` | Whole-batch totals; do not modify rollback collections |
| `supportsExactInputs`, `exactInputTotal` | Explicit exact-input support, without truncation for legacy providers |
| `eco$prepareExactFastPath(context, requested)` | Separate exact-count capability, unsupported by default |

Register just the FastPath contract with `ECOParallelCraftingProviders.registerFastPath(type, factory)` without advertising ordinary parallel slots. The facade checks direct implementations, registered FastPath factories, then parallel adapters that also implement FastPath. Ordinary `prepare` can additionally use the built-in ExtendedAE Plus bridge. Use `ECOFastPathFacade.registerProvider` for dispatch precedence or a job-aware single-push callback.

True means full acceptance. False or an ordinary exception guarantees no acceptance and permits CPU rollback. If acceptance is uncertain, throw [ECOIndeterminateBatchException](../src/main/java/cn/dancingsnow/neoecoae/api/me/provider/ECOIndeterminateBatchException.java) and stop for reconciliation; never refund then retry uncertain acceptance. Providers do not debit/refund CPU inputs or energy themselves.

External CPUs call `ECOFastPathFacade.prepare(...)` and single-use `PreparedBatch.submit(energyAccount)` in one server tick. Inputs remain in CPU inventory until the facade debits them. After true, account the returned totals once; later accounting failure cannot undo provider acceptance. `EnergyAccount.commit()` must not throw; persist energy refunds the network cannot accept. `prepareAllocated` has different ownership for preallocated inputs; read the facade Javadoc before using it. An external CPU that runs its own dispatch reads the provider's blocking mode with `ECOFastPathFacade.isBlocked(provider)` and uses `ECOBatchDispatchContext.isNormalRecipe()` to tell whether a single copy carries no durability or reusable-input state.

A provider whose output is ready before an ECO CPU records it can call `ECOParallelCraftingProviders.registerPostAccounting(providerClass, flush)` during common setup. An ECO CPU invokes the callback after it settles an accepted dispatch. The callback only delivers output the provider already owns and never runs a recipe again; anything the network rejects stays in the provider for its normal retry. Callback failures are isolated and do not undo the accounting.

[EcoFastpathHost](../src/main/java/cn/dancingsnow/neoecoae/api/fastpath/EcoFastpathHost.java) is a separate inspect/submit protocol obtained from an actual host integration, without global capability discovery or replacement of CPU transactions.

## Outputs, progress and machine diagnostics

[ECOCraftingOutputClaimSink.claimCraftingOutput](../src/main/java/cn/dancingsnow/neoecoae/api/me/output/ECOCraftingOutputClaimSink.java) accepts `ECOCraftingOutputClaimRequest(jobId, expected, actual, amount, mode)`, combining job identity, expected demand, actual output routing and accounting. Expected and actual keys may differ.

Remove only the returned `claimedAmount()` from the producer's physical buffer. Keep unclaimed resources. Inspect `deliveredToRequester()`, `deliveredToNetwork()` and `storedInCpu()`; never deliver an already claimed amount through another path. `SIMULATE` transfers nothing.

| Entry point | Responsibility |
| --- | --- |
| [ECOCraftingOutputRouter](../src/main/java/cn/dancingsnow/neoecoae/api/me/output/ECOCraftingOutputRouter.java) | Route output to a CPU by job ID |
| [ECOJobOutputReceiver](../src/main/java/cn/dancingsnow/neoecoae/api/me/output/ECOJobOutputReceiver.java) | Accept Worker outputs and surplus |
| [ECOVirtualCraftingCompletionSink](../src/main/java/cn/dancingsnow/neoecoae/api/me/completion/ECOVirtualCraftingCompletionSink.java) | Accept virtual completion counts, not necessarily finish the whole job |
| [ECOCraftingProgressSink](../src/main/java/cn/dancingsnow/neoecoae/api/me/progress/ECOCraftingProgressSink.java) | Report completed work without delivering resources |
| [ECOCraftingProgressView](../src/main/java/cn/dancingsnow/neoecoae/api/me/progress/ECOCraftingProgressView.java) | Read progress, elapsed time, key-type work and optional parent progress |

Do not report progress twice if the output path already recorded it. This branch has no machine-status reader registry; providers can expose processing targets through [ECOProcessingTargetProvider](../src/main/java/cn/dancingsnow/neoecoae/api/me/diagnostics/ECOProcessingTargetProvider.java). Observations must not load chunks or advance machines.

[ECOVirtualCraftingCoolantRegistry.register(fluidId)](../src/main/java/cn/dancingsnow/neoecoae/api/me/cooling/ECOVirtualCraftingCoolantRegistry.java) extends the virtual-crafting fluid allowlist. A qualifying `neoecoae:cooling` recipe and normal cooling, structure and power requirements still apply. Registration is idempotent; `unregister` removes custom entries while preserving built-ins. The registry is process-wide, not saved in worlds.

## Pattern semantics and insertion

Standard patterns need only AE2 `IPatternDetails`. Register special [ECOPatternSemanticAdapter](../src/main/java/cn/dancingsnow/neoecoae/api/me/pattern/ECOPatternSemanticAdapter.java) instances with `ECOPatternSemanticsRegistry.register(id, priority, adapter)`:

- Extend the generic analysis while preserving the same physical pattern instance.
- Return `ECOPatternSemantics.unsupported(...)` when accurate analysis is unavailable.
- Higher priority wins, with ID ordering for ties; only the first matching adapter applies. Analysis failure does not fall through to a more permissive adapter.
- Normalized input/feedback amounts stay exact; actual inputs must still satisfy `IInput.isValid`.

Execution optimization requires separate `ECOExecutionOptimizationRegistry` authorization. `VERIFIED_ASSEMBLER` cannot turn arbitrary processing into virtual crafting. Wrappers implement [ECOPatternWrappers.Wrapper](../src/main/java/cn/dancingsnow/neoecoae/api/me/pattern/ECOPatternWrappers.java) or register a specific contract/accessor; delegate names are not guessed. Registration changes invalidate related caches and old optimization credentials; avoid changing contracts mid-calculation.

For encoded items, obtain `grid.getService(IECOPatternStorageService.class)`, construct [ECOPreparedPattern](../src/main/java/cn/dancingsnow/neoecoae/api/ECOPreparedPattern.java) from the item, its matching decoded pattern and `AEItemKey.of(encoded)`, then call `insertPreparedPatternReporting`.

| Result | Ownership |
| --- | --- |
| `INSERTED` | Complete the source transfer according to [ECOPatternInsertion](../src/main/java/cn/dancingsnow/neoecoae/api/ECOPatternInsertion.java) |
| `ALREADY_PRESENT` | The recipe exists; this does not mean the source item was accepted |
| `NO_SPACE` | Retain the source and retry after capacity changes |
| `INCOMPATIBLE/NO_TARGET` | Retain the source and report the missing compatible target |

Physical item storage returns no blank. When a container absorbs the recipe, `consumedSource()` is true: deliver `blankReplacement()` before clearing the source. Persist partially completed transfers to prevent duplicate insertion or blank returns.

Writable node services implement [IECOPatternStorage](../src/main/java/cn/dancingsnow/neoecoae/api/IECOPatternStorage.java); `KnownUnique` methods require proof of uniqueness. Directory hosts use [PatternStorageHost](../src/main/java/cn/dancingsnow/neoecoae/api/PatternStorageHost.java) and [AuxiliaryPatternHolder](../src/main/java/cn/dancingsnow/neoecoae/api/AuxiliaryPatternHolder.java) to expose real slots, revisions and stable content ordering. This branch has no `allowsPatternMigrationSource()` authorization method on the host interface.

An ECO catalog host can participate without implementing AE2's `PatternContainer`. In [PatternCatalog.PatternLocation](../src/main/java/cn/dancingsnow/neoecoae/grid/pattern/PatternCatalog.java), `bus()` returns the ECO host and `physicalSlot()` identifies its slot. For an external AE2 container without an ECO host, `bus()` returns null and `eco()` is false. Check `container()` before using terminal features. It returns null for a catalog-only host. If the same object implements both interfaces, both accessors return it. The existing `PatternLocation(PatternContainer, int)` constructor remains available.

For catalog indexing and eligible migration sources, `getPatternSlotCount()` selects a prefix of `getPatternSlotInventory()` starting at slot 0. The effective count is bounded by zero and the inventory size. Shrinking the range leaves the hidden stacks in place. Hosts publish auxiliary contents, revisions and available space separately, even with zero physical slots.

For an add-on pattern bus with its own inventory, call `IECOPatternStorageService.onPatternSlotsChanged` after updating the inventory on the server thread and before notifying preview viewers. Pass the pre-batch revision and all changed physical slots, or `{-1}` if the layout or effective count changed. The catalog also checks revisions and the effective count for non-built-in hosts as a fallback.

Claim external candidates under an owner UUID and release claims on every exit path. Remove candidates after clearing the source. An unfinished scan can still expose usable candidates; discard old slot references after topology changes.

## Storage cells and exact amounts

Terminal exact-amount sources may implement `crafting.display.terminal.SparseExactAmountSource` to report only resources that the ordinary long listing cannot represent faithfully. `neoecoae$exceptionalAmount(key)` returns `null` when the ordinary listing is exact for that key, or the key is currently hidden. Sparse and ordinary queries must use identical visibility, access and restore-lock rules. When combined with `StorageListingDelta`, its version must cover exact changes even when the long projection is unchanged. Existing `ExactAmountSource` and `CombinedExactAmountSource` implementations remain valid; the latter's new three-argument listing overload accepts primitive long callbacks for faithful ordinary quantities and defaults to the original exact callback.

Register handlers with `ECOStorageCells.register(IECOCellHandler)`. `getCellInventory(stack, saveProvider)` may return null. On cell replacement or host unload, call `releaseCellInventory` so the handler saves/releases owned state. [IECOStorageCell](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IECOStorageCell.java) defines inventory behavior; [IECOStorageCellItem](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IECOStorageCellItem.java) and [IBasicECOCellItem](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IBasicECOCellItem.java) expose item capabilities.

For `ICellHost`, install exactly one valid cell; null requests removal, while `ItemStack.EMPTY` does not. Check `isItemValid/canExtractCell`, call void `setCellStack`, then re-read the slot before transferring source/old-cell ownership. Do not mutate its returned live stack. [IECOStoragePriorityHost.setStoragePriority](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IECOStoragePriorityHost.java) saves and refreshes mounts on the server.

Addon drives should mount cells with [`StoragePriority.mountPriority(hostPriority, cellPriority)`](../src/main/java/cn/dancingsnow/neoecoae/api/storage/StoragePriority.java). It adds the signed cell offset to the host priority and clamps the sum to the `int` range. When the host priority is `Integer.MAX_VALUE`, an offset of `0` preserves that value. The infinite storage view passes `false` to the boolean overload and receives `Integer.MAX_VALUE - 1` in this case. The deprecated `gui.storage.StoragePriority` forwards to the API for binary compatibility.

`ECOBigIntegerStorage.insert(storage, key, amount, mode, source)` returns the **inserted amount**, not the remainder. Within long it uses normal AE2 insertion. Beyond long it prefers exact storage; otherwise it attempts one `Long.MAX_VALUE` segment without looping. Exact implementations must return an amount between zero and the offered total. `extract(...)` returns the amount actually extracted and prefers `extractBigInteger`; its default implementation extracts at most `Long.MAX_VALUE` through the ordinary API, without draining the full request automatically.

| Optional capability | Requirement |
| --- | --- |
| [IECOStorageMigrationCell](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IECOStorageMigrationCell.java) | Lossless enumeration, clearing, simulation, persistence and recovery before migration; amounts beyond long also require exact reads and insertion |
| [IECOBulkMarkableCellItem](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IECOBulkMarkableCellItem.java) | Enables the marking UI, without registering a backend |
| [IECOBulkDisplayCell](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IECOBulkDisplayCell.java) | Exposes the complete compression chain and effective display cutoff |

This branch has no general `INativeMEStorageRestrictedItem` restriction interface. Native ME drive compatibility depends on the actual cell implementation. Infinite cells still need complete migration support and explicit eligibility.

### Per-cell priority

Keep one [ECOStorageCellPriorities](../src/main/java/cn/dancingsnow/neoecoae/api/storage/ECOStorageCellPriorities.java) instance per host. Handle requests on the owning server thread and validate the player's menu or equivalent request context first. Supply only current member drives, excluding display-only entries. Reads on either side may call `canConfigure` repeatedly. Keep it free of side effects. Check locally available conditions on the client. On the server, enforce formation, level, distance and any additional player or network rules your host defines.

`resolve()` checks host access, membership, drive position, installation UUID and cell eligibility. [IECOConfigurableCellDrive.canExtractCell()](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IECOConfigurableCellDrive.java) checks whether the cell can be removed. Player access requires the host predicate. If you call `setConfiguredCellPriority()` directly, authorize the change first.

- `getSelectedTarget()` returns the stored target without validation. It may be stale and grants no permission. `getPriority()` and `getSelectedPriority()` resolve the target again and return zero on failure. Zero is also a valid priority.
- On the server, `select()` clears the player's selection if resolution fails. `setPriority()` and `changePriority()` resolve the supplied target independently. They leave the selection unchanged on failure and select the target before writing on success. Neither requires a prior selection. Changes by delta clamp to the `int` range.
- The client ignores these three operations. Call `clear(player)` when the host no longer needs that player's selection.

### Installed-cell workbench

Implement [IECOConfigurableCellHost](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IECOConfigurableCellHost.java) on the placed controller. Connect `StorageHostUI.CellActions.openConfiguration` to `openCellConfiguration`. The four-argument constructor and `CellActions.NONE` leave this action unavailable. On the owning server thread, validate the current menu or equivalent request context before calling the default method. It requires a player in the controller's level with an empty cursor. Override `returnToCellWorkbenchHost` if the host uses a different menu from LDLib's block UI.

The workbench may call `canPlayerInteract(player)` repeatedly on both sides. Keep it free of side effects. The built-in host checks the level, the controller block type and a distance of at most 8 blocks from the controller's center. Check locally available conditions on the client. The server makes the final decision and must enforce any additional player or network rules your addon defines.

Return only current member drives from `getStorageDrivesForIntegration()`. Exclude display-only entries. The server checks formation, host access, drive membership and the cell's installation UUID and eligibility when opening. The workbench also checks the viewer and, on the server, the same live stack. [IECOCellWorkbenchDrive.canExtractCell()](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IECOCellWorkbenchDrive.java) determines whether the cell can be removed. Player access is a separate check. An authorized viewer can configure and remove the cell under the workbench rules. There is no read-only mode.

## Workstation recipes and modules

[LargeWorkstationRecipes](../src/main/java/cn/dancingsnow/neoecoae/recipe/LargeWorkstationRecipes.java) `getAll(level)` returns display representatives, `getGroups(level)/getGroup(level, id)` exposes groups, and `getAvailable(level, LargeWorkstationModule)` returns executable variants for the installed module. Group `availableVariants(module)` preserves original batch sizes and costs. Persist the actual variant ID returned by `findScaled`. A display representative grants no execution permissions or arbitrary smaller batches.

[LargeWorkstationRecipe](../src/main/java/cn/dancingsnow/neoecoae/recipe/LargeWorkstationRecipe.java) preserves source ID/type, inputs, outputs, processing time and AE/FE costs. `processing(ticks, feEnergy, feAlternative)` describes source time/FE; `energy()` is the AE budget. Nonzero AE and FE with alternative false require both; true makes them alternatives. FE-only recipes set AE to zero. In this revised 20.5.2 build, new Large Integrated Workstation runtime batches take 1 tick; JEI/EMI still show source time and throughput depends on parallelism. Source time is not the runtime progress duration.

### Forge addon extensions

Check features with `api.extension.ECOAddonApi.supports(feature)`. Use addon-owned registration IDs. Higher priorities run first, with ties sorted by ID. Register matching rules on both sides during initialization. Declare client models before baking.

- `ECOWorkstationRecipeAdapters` selects an adapter by recipe type. Preserve the original recipe ID and type. New adapters cover regular, AdvancedAE, ExtendedAE and AE2LT sources. Registering or removing an adapter or module invalidates the index on the next lookup. Accepted batches retain their agreed costs and outputs.
- `ECOWorkstationModules` assigns dedicated cards to the three integration families. Use a distinct item per card. Regular recipes remain available. Use `group.upgradeCards()` for displays and `LargeWorkstationRecipes.findForModule` for the installed card. Existing enum and block state values remain valid.
- `ECOPowerProfiles` returns total idle draw including cell drain. Return null to defer to the next provider. Call `refreshIdlePower()` to refresh loaded hosts. `IECOTier.supportsFeature` controls switches, virtual crafting, infinite storage hosts and infinite storage cells independently.
- `ECOMultiblockDefinitions` supplies build definitions. `ECOMultiblockParts` and `ECOMultiblockRequirements` participate in validation. Functional cores need compatible block entities, facing and tier. Close the session returned by `ECOMultiblockReplacement.begin` when done.
- `IECOComputationCellItem` and `ECOComputationCells` describe memory tiers and capacities. Register cables per host block and tier through `ECOComputationModels`. Declare dynamic models with `registerAdditionalModel`.
- `ECOStorageChannelDisplays` supplies aliases, names, sort order, colors and 8×8 icons and swatches. Implement `INativeMEStorageRestrictedItem` for stack-sensitive insertion restrictions on native ME chests and drives.

`isFePreferred()` reads the controller's saved supply priority; `togglePowerPriority()` changes it on the owning server thread. A payment uses the preferred source first and combines the remainder with the other source at AE2's configured conversion rate. Independent AE and FE budgets are added, while an alternative recipe selects one budget at acceptance. Changing priority never reprices an accepted batch. `NEIntegratedWorkingStationCluster.getInputHatch()` remains the ordinary lower inlet; `getSmartCoolingController()` returns the optional upper component directly behind the controller. Both may be present and both getters may return `null`.

Read workstation temperature in kelvin with `getTemperatureKelvin()`; `getTemperature()` retains the legacy 0–100 scale. For the smart cooling controller, use `getTargetTemperatureKelvin()` and `setTargetTemperature(double)`; the original integer target accessors still use the legacy percentage.

### Custom workstation coolants

`CoolingRecipeBuilder.workstationCoolingRate(double)` and `workstationParallelism(int)` correspond to `workstation_cooling_rate` and `workstation_parallelism` in JSON. KubeJS exposes the same camelCase methods. Rates use K/s at 100 mB/t. MEDIUM scales by temperature. Parallelism applies to active overclocked cooling in NONE mode. Omitted or zero values interpolate between tiers 0, 2, 6 and 9, capped at the tier 9 default. Recovery fluids need a valid recipe and the `neoecoae:workstation_recovery_coolants` fluid tag. Virtual crafting uses its own registry.

## Built-in tier values

Tier value providers receive a built-in tier and its default [ECOTierValues](../src/main/java/cn/dancingsnow/neoecoae/api/ECOTierValues.java) and return the complete replacement (use `withCpuThreads` and friends for single fields), or null to delegate. They cover crafting parallel, overclocked parallel, CPU accelerators, threads, crystal-array bytes and the default component idle power; storage-cell bytes and energy-cell capacity are fixed when the item or block entity is created and are not covered. Register on both logical sides during setup and keep results a pure function of the arguments: thread counts size a threading core's CPU slots, loaded cores keep their size, and saved jobs beyond a reduced count are not restored. `ECOTier.getDefaultValues()` returns the built-in numbers. Custom `IECOTier` implementations return their own getters and bypass providers.

## Staged multiblock replacement

On the server thread, call `ECOMultiblockReplacement.begin(level, hostPos, targetFootprint, 100)` before changing any blocks. Supply the entire destination footprint, including reused parts. The session adds the host and old cluster members, rejects unloaded or overlapping positions, holds their chunks, and detaches the old cluster without clearing the formed appearance. ECO suspends its built-in system hosts and formation checks only for the reserved positions; ordinary construction is unaffected elsewhere.

Keep the returned `Session` across ticks. For each step use `session.replace(pos, expectedState, displayState)` and handle `false` before advancing. ECO writes the exact supplied state with regular placement/removal callbacks; choose the formed, orientation and visibility properties for the replacement, and synchronize any addon-owned renderer state yourself. The session does not protect against player edits, move inventories or jobs, charge items, or implement refunds. If you override host ticks, appearance methods or calculators, check `ECOMultiblockReplacement.isActive(level, pos)` before running your own logic, including appearance writes after `super.updateState(...)`. Do not set the host's `buildInProgress` flag for the session.

After the last step, call `session.close()` to release the positions and request one rebuild from the current host. Timeout (1–1200 server ticks) also closes the session; check `session.isOpen()` before continuing a deferred task. Closing never rolls back blocks; if the resulting structure is incomplete, loaded ECO parts that did not rejoin a cluster refresh to their unformed appearance. Shutdown or level unload discards the runtime session. To support restart, persist the migration and its resource custody in the addon, then open a fresh session before resuming writes.

## Panels and models

A block entity with a separate crafting interface at its own position can implement `CraftingPatternMenuHost`. Return the same interface instance for decoding, validity checks and preview sync. On the server, provide an immutable layout key that changes when slot addresses become stale. Open the interface with `BlockUIMenuType.openCraftingPatternInterface(player, delegate)`.

Host subclasses can override `getCraftingControllerPanelState` or `getComputationControllerPanelState` to describe their members. `isCraftingPanelVirtualMode` and `getVirtualCraftingBlockedNotice` control the crafting capacity display and its tooltip. Internal drives can supply a read-only icon with `ICellHost.getBuiltInCellForDisplay`. Storage hosts can override `hasBuiltInInfiniteComponents` to make the infinite component slot read-only.

Storage host subclasses can override `ECOStorageSystemBlockEntity#getBuiltInInfiniteComponentCount()` to declare a fixed component count. A positive count replaces the physical slot for qualification and read-only display; 64 meets the component requirement without creating items. Return the same count on the client and server. A count of zero keeps the physical slot, and this hook does not alter the drive or domain requirements.

A detached internal storage drive may count toward infinite mode while its owning host is loaded and formed. Return the actual installed stack from `getBuiltInCellForDisplay`, not a copy, and deny extraction. Use a permanently empty cell that passes the usual tier and empty-cell checks. This does not mount the internal cell as ordinary storage or include it in legacy migration.

During Forge registry events, register custom tiers and cell types with matching IDs on both sides in the synchronized registries exposed by [NERegistries.Keys](../src/main/java/cn/dancingsnow/neoecoae/all/NERegistries.java). Implement required `IECOTier` values and use `supportsComponentTier` for component compatibility. This interface has no `supportsFeature` or build-definition overload. Registry values are available after initialization, not during static initialization.

`IECOTier.getPanelTierName()` supplies names, `getHostMarkerTexture()` supplies markers and `getPanelAtlas(String)` replaces full atlases for that tier. Null preserves defaults. Resolution is tier atlas, the global `ui-eco` provider in this branch's UI compatibility layer, then original image. Preserve atlas dimensions and crop layout.

| atlas argument, without `ui-eco:` | Default under `assets/neoecoae/textures/guis/` |
| --- | --- |
| `Computation-BACKGROUND_ATLAS` | `eco_cpu_controller.png` |
| `Computation-WIDGETS_ATLAS` | `cpu_widget.png` |
| `Storage-CONTROLLER_ATLAS` | `storage/storage_controller.png` |
| `Storage-ATLAS` | `storage/storage_widget.png` |
| `Crafting-CONTROLLER_ATLAS` | `crafting_controller.png` |
| `Crafting-WIDGETS_ATLAS` | `crafting_widgets.png` |

Blocks implement `IHostPanelTextureProvider.getPanelTexture(BlockState, Part)` for members, tier badges and markers. The five-argument overload adds `index, active, hovered` for status/buttons and delegates to the two-argument method by default. Use actual placed state; null falls back per state.

| Part | Separate image layout |
| --- | --- |
| `COMPUTATION_UPPER` | 10×5 |
| `COMPUTATION_CORE/COMPUTATION_LOWER` | 10×6 |
| `STORAGE_TIER/COMPUTATION_TIER/CRAFTING_TIER` | 13×18 |
| `STORAGE_MARKER/COMPUTATION_MARKER/CRAFTING_MARKER` | 13×16, two stacked 13×8 markers |
| `COMPUTATION_STATUS` | 12×12 |
| `COMPUTATION_SWITCH/CRAFTING_MODE` | 15×26 |

Status indices 0–5 represent connection, lite crafting, cycles, fast planning, normal switch and high-energy switch; hovered is false. The high-energy blue state uses column 5, its pink state column 4. Computation switch indices 0–2 are lite crafting/cycles/fast planning; crafting indices 0–1 are active cooling/overclock, with active/hovered selecting state images.

When constructing panels such as [StorageHostUI](../src/main/java/cn/dancingsnow/neoecoae/gui/storage/StorageHostUI.java), use overloads accepting `Supplier<IECOTier>` and `Supplier<BlockState>`. The server captures placed-state texture IDs for synchronization; old factory signatures remain available.

Register `ECOCellModels.register` and `ECOComputationModels.registerCellModel/registerCableModel` on the client. Deferred item registration accepts `Supplier<? extends Item>`; the cable signature is `(IECOTier, ResourceLocation normalModel, ResourceLocation formedModel)`. This branch has no host-block cable overload, dynamic model provider or `registerAdditionalModel` entry point. Register extra models through Forge client model events. Panel providers change images, not button semantics.

### Workstation color palettes

An addon can reuse the large integrated workstation's screen and light masks without copying them or registering Java code. Add a `neoecoae:workstation_palette` source to the addon's `assets/minecraft/atlases/blocks.json`. Minecraft combines sources from that file across resource packs, so the addon only needs to list its own palette:

```json
{
  "sources": [
    {
      "type": "neoecoae:workstation_palette",
      "palettes": {
        "addon:amber": "addon:block/workstation/colormap/amber"
      }
    }
  ]
}
```

The value in this example loads `assets/addon/textures/block/workstation/colormap/amber.png`. Supply a one-row PNG with at least seven swatches: screen dark, middle, light; lamp dark, light; and bright frames for the working dark and light lamps, in that order.

The key chooses the generated sprite namespace and directory. For `addon:amber` the prefix is `addon:block/working_station/controller_formed/colored/amber/`. Append `controller_formed_screen_on/dark`, `controller_formed_screen_on/middle`, or `controller_formed_screen_on/light` for the screen; `controller_formed_light/dark` or `controller_formed_light/light` for the idle lamps; and `controller_formed_light/dark_working` or `controller_formed_light/light_working` for the animated lamps. Use the resulting sprite IDs directly as model texture values, without `textures/` or `.png`.

Short keys such as `normal` still use the `neoecoae` namespace, regardless of the palette image's namespace. An explicit PNG at a generated sprite's texture path takes precedence over the generated sprite.

## Integration diagnostics

[ECOCraftingServiceDiagnostics.neoecoae$describeCpuSelection](../src/main/java/cn/dancingsnow/neoecoae/api/me/diagnostics/ECOCraftingServiceDiagnostics.java) describes CPU eligibility; [ECOPatternPushDiagnostics.neoecoae$getPushDiagnostics](../src/main/java/cn/dancingsnow/neoecoae/api/me/diagnostics/ECOPatternPushDiagnostics.java) reports recent push failure. Diagnostics do not authorize replay, refunds or skipped checks.

Include actual JAR/dependency versions, action source, options, planning status, submission results and provider acceptance/delivery logs in compatibility reports. Signature/contract checks establish API behavior; machine transactions, assets and modpack interoperability require runtime validation.

Branch-specific investigations: [ECO CPU submission feedback](diagnostics/ECO_CPU_SUBMISSION_INVESTIGATION_ZH_CN.md) and [GTLCore pattern providers](compatibility/GTLCore_PATTERN_PROVIDER_ZH_CN.md). Their dated results describe their recorded environments and are not a guarantee for every modpack.
