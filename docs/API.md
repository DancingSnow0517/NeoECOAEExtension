# NeoECOAE API integration guide

[简体中文](API_ZH_CN.md) · [Project](../README.md) · [API sources](../src/main/java/cn/dancingsnow/neoecoae/api)

For addon authors targeting this **Minecraft 1.21.1 / NeoForge / Java 21** branch. The mod version is `mod_version` in [gradle.properties](../gradle.properties); dependencies and publishing are configured in [build.gradle](../build.gradle). Use documentation from the same revision as the target JAR.

## Dependencies and compatibility

The API ships in the full mod JAR, without a separate `-api` artifact. Publishing targets a local `repo/` directory; the build declares no public Maven endpoint. In an addon already configured for NeoForge, AE2 and Java 21:

```groovy
dependencies {
    compileOnly files("libs/neoecoae-21.2.11.jar")
    localRuntime files("libs/neoecoae-21.2.11.jar")
}
```

Replace the version with the tested artifact. `localRuntime` is for ModDevGradle development runs; omit it if the mod is supplied another way. Do not bundle another copy of NeoECOAE into the addon. Declare the dependency in your addon's `neoforge.mods.toml`:

```toml
[[dependencies.examplemod]]
modId = "neoecoae"
type = "required"
versionRange = "[21.2.11]"
ordering = "AFTER"
side = "BOTH"
```

Replace `examplemod` and the version range. Optional integrations use `type = "optional"` and isolate ECO references in classes loaded only after checking that the mod is present. Optional metadata alone does not prevent Java linkage errors. See [LICENSE](../LICENSE).

[ECOAddonApi](../src/main/java/cn/dancingsnow/neoecoae/api/extension/ECOAddonApi.java) currently has `VERSION == 1`. Its `supports(feature)` checks only the addon extension families below, not the entire crafting API. Within one API major version on the same Minecraft/loader branch, those contracts retain existing signatures and add overloads/default methods. JARs from different Minecraft versions are not interchangeable. Other public implementation classes do not automatically carry that compatibility policy.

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
| Tiers, structures, workstations | [Addon extension registration](#addon-extension-registration) |
| Host panel appearance | [IECOTier](../src/main/java/cn/dancingsnow/neoecoae/api/IECOTier.java), [IHostPanelTextureProvider](../src/main/java/cn/dancingsnow/neoecoae/api/IHostPanelTextureProvider.java); [panels and models](#panels-and-models) |

## Crafting fluid hatches

[ECOFluidInputHatchBlockEntity](../src/main/java/cn/dancingsnow/neoecoae/blocks/entity/crafting/ECOFluidInputHatchBlockEntity.java) and [ECOFluidOutputHatchBlockEntity](../src/main/java/cn/dancingsnow/neoecoae/blocks/entity/crafting/ECOFluidOutputHatchBlockEntity.java) expose a stable `public FluidTank getFluidTankHandler()`. New addons should use this method for panels and handler integration; its name, parameters and return type are retained within the same Minecraft/loader branch. The input hatch also exposes `public long getStoredFluidAmount()` for the exact amount in mB. Its ordinary int-sized handler view saturates at `Integer.MAX_VALUE`; never overwrite exact stock with that projection.

Builds fixing #143 retain both input-hatch binary read signatures: 21.2.10's `tank: FluidTank` and 21.2.11's `tank: LongFluidTank`. Both reference the same buffer. A compatibility superclass supplies the older descriptor and is not an addon extension point. The fields only support existing binaries: callers may read and operate on the buffer, but must not replace either field reference. Adding a getter alone cannot repair existing JARs, so both field signatures remain available. The output hatch also retains its original `tank: FluidTank` field.

Handler operations and quantity reads follow the server-thread, simulation/execution and accepted-quantity rules below. The output hatch's registered fluid capability remains drain-only; third-party capability queries should use NeoForge capabilities rather than bypassing that restriction through the getter.

## Threads, registration and ownership

The JEI multiblock transfer handler uses `IRecipeTransferContext`; load this class only on the client when JEI is present. Actual pattern encoding reports completion or failure; preview checks do not send completion notifications. JEI 19.70.0.467 still requires the six-argument `transferRecipe` declaration, but the handler rejects calls to it.

Begin planning on the owning server thread: it captures grid inventory before handing work to the executor. Submission, provider acceptance, storage mutations and output claims also run on that thread. The caller checks player/machine access before calculation and again before submission; these low-level APIs do not authenticate callers.

Poll `Future.isDone()` from a later tick before calling `get()`. Clear the stored request reference before consuming it so a plan can be submitted only once. Cancel requests when their menu, machine or grid disappears. Handle cancellation, `ExecutionException`, interruption and executor `RejectedExecutionException`. Never block a server tick waiting for a result.

Register once during initialization, using stable addon IDs. Process-wide registrations survive world changes; retain listener/policy instances for removal. Description and preparation callbacks are read-only. Pattern semantic callbacks may run on planning threads and must not access mutable world state or move resources. Register client models before baking; keep client-only classes out of common initialization.

Quantities use the corresponding AEKey's units. Simulation changes no resources. Transfer ownership only for the returned accepted amount, retaining rejected resources; requested amounts, previews and progress displays are not receipts.

## Planning and submission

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

Built-in bridges explicitly select ECO planning for AE2 crafting cards (including addons using `MultiCraftingTracker`) and ME Requester automatic orders. The request node must be online, fast planning must be enabled, and an ECO computation host must accept the action source. Cycle, substitution and fuzzy options are captured from the grid when ordering; otherwise the original calculation entry remains in use.

| Option | Contract |
| --- | --- |
| `cyclePlanningEnabled` | Allow unavoidable cyclic components into the solver |
| `ignorePatternSubstitutions` | Legacy API name for default planning, enabled by default (true); false selects the UI Deep Planning Mode. Default planning has no extra mode label: one producer per material, no route retries or substitutions; proven one-to-one unchanged encoded inputs are reserved as working stock, while changed or ambiguous returns are not reused; physical byproducts are credited, secondary-only producers are filled once from selected patterns, and acyclic materials allow at most one supplemental expansion. Enabled cycles use the fixed-route cycle solver; disabled cycles require captured stock and verified output allocations. Marked processing inputs match by item ID without switching to full planning |
| `fuzzyPlanningItemIds` | Ignore components for selected items during planning; actual inputs must still pass pattern validation |
| `planningLogEnabled` | Legacy compatibility field; logging uses the global Calculating debug configuration |

`ECOPlannerOptions.from(settings)` captures current options. `from(null)` enables lite crafting, disables cycle planning, and uses an empty fuzzy set. Mutating shared grid settings requires authorization. Check source-specific eligibility with `neoecoae$hasComputationHost(source)`.

`REPORT_MISSING_ITEMS` retains the original request and shortage report. `CRAFT_LESS` may return a smaller amount; read `plan.finalOutput().amount()`. A non-null plan can be a simulation report. Read status, `exactMissingItems()`, `theoreticalBytes()` and `trace().diagnostics()` through [ECOCraftingPlanDiagnostics](../src/main/java/cn/dancingsnow/neoecoae/api/me/diagnostics/ECOCraftingPlanDiagnostics.java) or [ECOPlanningResultRegistry.find](../src/main/java/cn/dancingsnow/neoecoae/api/me/planning/ECOPlanningResultRegistry.java); verify `resolveContract(...).executable()` before submission. Do not assume every plan provides stage `executionPlan()` metadata.

`withSubmissionAlias` binds metadata only during a synchronous submission callback. Keep execution identity intact; do not copy or scale task vectors to reuse another plan's metadata. The registry is bounded and expiring, not persistent storage.

`ECOPlanningService.begin` still returns `Future<ICraftingPlan>`. Candidates remain private until bounded optimization selects one final result. A completed confirmation result is never replaced by a later background candidate. Addons continue to manage requests through the Future completion and cancellation contract.

Exact materials and recipe counts use [PlannerAmount](../src/main/java/cn/dancingsnow/neoecoae/grid/crafting/amount/PlannerAmount.java): long for small values, a U128 magnitude with a separate sign for the middle tier, and BigInteger beyond 128 bits. U128 covers finite values from `0` to `2^128-1`; it does not indicate unlimited supply or cap the total of an exact order. Read `exactUsedItems()`, `exactEmittedItems()`, `exactMissingItems()` and `exactPatternTimes()`, calling `toBigInteger()` when needed. Never replace the exact ledger with AE2's bounded long projections.

### Confirmation reports

Add-ons can pass an already calculated plan to `ECOCraftingGraphPlan`. The requested amount, stock, shortages and firing counts use `BigInteger`; each `Step` lists inputs and outputs **per firing**. `snapshot()` only builds a read-only display snapshot; it does not plan, reserve or submit. On the client, call `ECOCraftingGraphClient.open(parent, snapshot, plannerLabel)` to open the ECO tree and label its main view. It returns `false` for an undisplayable snapshot so the caller can retain its fallback. Standalone screens must arrange their own transport; the built-in Thunderbolt confirmation integration reuses ECO's revisioned report synchronization.

[ECOCraftConfirmMenuMode](../src/main/java/cn/dancingsnow/neoecoae/api/me/menu/ECOCraftConfirmMenuMode.java) separates material readiness through `neoecoae$diagnosticsReady()` from graph readiness through `neoecoae$graphReady()`. `neoecoae$hasByteEstimate()` indicates an available estimate; only `neoecoae$hasCompleteByteEstimate()` indicates a complete estimate. Custom screens enable actions according to these states and label partial costs accordingly.

Materials and the graph share `neoecoae$getDisplayedPlanRevision()`. Receive material data with `neoecoae$setMaterialReport(version, report, cycles)` and the complete graph with `neoecoae$setDiagnostics(version, graph, cycles)`. Before submission, call `neoecoae$lockDisplayedPlan(revision)` with the displayed revision. On rejection, `neoecoae$getPlanRejection()` gives the translation key for replan or review. A negative revision is reserved for native plans. `neoecoae$getReportSyncFailure()` values 1 and 2 indicate material and graph synchronization failures respectively.

[CraftingGraphSnapshot](../src/main/java/cn/dancingsnow/neoecoae/grid/crafting/planner/report/snapshot/CraftingGraphSnapshot.java) exposes material-stage data through `materialReport()`. In a complete graph, `CycleGroup.recursion()` provides initial stock and bounded exact checkpoints. Each `RecursionLayer` carries PlannerAmount inputs, inventory and firing counts; `folded` marks repeated steps represented together. `Recursion.complete()` may describe execution conditional on supplying missing materials and does not replace the submission contract's executability check. The report wire protocol is now 7; server and client protocols must match.

The server serializes menu report fields over successive ticks. Only compression of large, detached byte arrays runs in the background. Treat the submitted graph and cycle lists as immutable until the transfer finishes. Clients still receive one complete revision; use the readiness flags rather than assuming the report arrives on the next tick.

### Exact parent orders

`ECOBigOrderRequest` accepts positive `BigInteger` totals, currently limited to 1024 decimal digits. The helper's explicit target must be an eligible ECO CPU or its advertised idle ECO placeholder; ordinary AE2 CPUs cannot interpret the parent carrier.

`request.submit(callback)` binds the request to that exact carrier object for the synchronous callback. Do not submit a separately obtained `carrier()` later, copy the carrier or run the callback asynchronously. Its long output is a bounded projection. `fromPlanningResult` reads a long plan projection; construct the request directly for totals exceeding long.

The overloads of `ECOBigOrderAdmission.allows` that take `PlanningStatus` or `ECOPlanningResult` expose planner implementation types: pin the mod version if you call them directly. Submitting an `ECOBigOrderRequest` with an explicit goal and exact amount does not require either type.

The parent plans bounded child segments against fresh inventory. [ECOBigOrderPlanner.begin](../src/main/java/cn/dancingsnow/neoecoae/grid/crafting/planner/ECOBigOrderPlanner.java) probes one segment without creating a parent. [ECOBigOrderAdmission.allows](../src/main/java/cn/dancingsnow/neoecoae/api/me/bigorder/ECOBigOrderAdmission.java) checks diagnostic/forced admission; forced mode creates no materials and does not accept unknown or unsupported routes. Read exact parent state through `ECOCraftingProgressView.bigOrder()`.

The confirmation menu's full exact-plan submission and the segmented parent API have distinct contracts. Do not construct parent orders from internal menu adapters.

## Job events, attachments and policies

| Capability | Registration and contract |
| --- | --- |
| Lifecycle | `ECOCraftingLifecycle.register(listener)`; remove that instance with `unregister`. Callbacks: `onJobStarted`, `onPatternDispatched`, `onJobFinished` |
| Persistent attachments | `ECOCraftingJobAttachmentRegistry.register(id, factory)`; implement [ECOCraftingJobAttachment](../src/main/java/cn/dancingsnow/neoecoae/api/me/attachment/ECOCraftingJobAttachment.java) `id/save/load/clear`, with an independent instance per job |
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

Register pattern-specific capacity during common setup with `ECOParallelCraftingProviders.registerFastPath(providerClass, adapter)`. The adapter resolves live capacity during preparation. This registration leaves ordinary parallel slots unchanged. `ECOFastPathFacade` resolves direct implementations, explicit FastPath adapters, combined parallel adapters, then built-in bridges. Native AE2 and AdvancedAE CPUs prefer registered FastPath or parallel providers. With smart doubling enabled, eligible AE2 processing patterns can also batch through the standard non-blocking pattern provider. `ECOBatchCapacityProvider` is deprecated.

True means full acceptance. False or an ordinary exception guarantees no acceptance and permits CPU rollback. If acceptance is uncertain, throw [ECOIndeterminateBatchException](../src/main/java/cn/dancingsnow/neoecoae/api/me/provider/ECOIndeterminateBatchException.java) and stop for reconciliation; never refund then retry uncertain acceptance. Providers do not debit/refund CPU inputs or energy themselves.

External CPUs call `ECOFastPathFacade.prepare(...)` and single-use `PreparedBatch.submit(energyAccount)` in one server tick. Inputs remain in CPU inventory until the facade debits them. After true, account the returned totals once; later accounting failure cannot undo provider acceptance. `EnergyAccount.commit()` must not throw; persist energy refunds the network cannot accept. `prepareAllocated` has different ownership for preallocated inputs; read the facade Javadoc before using it. An external CPU that runs its own dispatch reads the provider's blocking mode with `ECOFastPathFacade.isBlocked(provider)` and uses `ECOBatchDispatchContext.isNormalRecipe()` to tell whether a single copy carries no durability or reusable-input state.

An addon can validate its reusable-input model through `ECOFastPathFacade.prepareStatefulCalculator`. ECO owns cache validation and recipe reload tracking. The job-aware `ECOParallelCraftingProviders.registerFastPath` overload also registers ordinary single-copy dispatch with the current job UUID.

A provider whose output is ready before an ECO CPU records it can call `ECOParallelCraftingProviders.registerPostAccounting(providerClass, flush)` during common setup. An ECO CPU invokes the callback after it settles an accepted dispatch. The callback only delivers output the provider already owns and never runs a recipe again; anything the network rejects stays in the provider for its normal retry. Callback failures are isolated and do not undo the accounting.

Register external CPU support through `ECOExternalCrafting.register` during common setup for plan admission, explicitly selected Big Orders, and cancellation and restore callbacks. Outputs return through network storage like any AE2 machine. `ECOExecutionRuntime.forExternalCpu` and `restoreExternalCpu` bind scheduler progress by task ID. The calling CPU owns its remaining-count ledger.

[EcoFastpathHost](../src/main/java/cn/dancingsnow/neoecoae/api/fastpath/EcoFastpathHost.java) is a separate inspect/submit protocol obtained from an actual host integration, without global capability discovery or replacement of CPU transactions.

## Outputs, progress and machine diagnostics

[ECOCraftingOutputClaimSink.claimCraftingOutput](../src/main/java/cn/dancingsnow/neoecoae/api/me/output/ECOCraftingOutputClaimSink.java) accepts `ECOCraftingOutputClaimRequest(jobId, expected, actual, amount, mode)`, combining job identity, expected demand, actual output routing and accounting. Expected and actual keys may differ.

Remove only the returned `claimedAmount()` from the producer's physical buffer. Keep unclaimed resources. Inspect `deliveredToRequester()`, `deliveredToNetwork()` and `storedInCpu()`; never deliver an already claimed amount through another path. `SIMULATE` transfers nothing.

Final output is offered to the requester first. Explicitly rejected remainders are offered to ME storage; anything storage also rejects remains in the CPU for retry. Only actual delivery advances final-output progress, and completion waits for pending recipes and physical returns to clear. A requester or storage exception suspends the job with the persisted `FINAL_OUTPUT_DELIVERY_UNCERTAIN` diagnostic and stops automatic delivery to avoid replaying output with unknown acceptance.

Output claims also retain same-key cycle feedback and deliver at most the remaining requested final amount. Surplus stays in the CPU for ordinary inventory return after completion; substituted-output delivery markers do not keep an overproducing job busy indefinitely.

| Entry point | Responsibility |
| --- | --- |
| [ECOVirtualCraftingCompletionSink](../src/main/java/cn/dancingsnow/neoecoae/api/me/completion/ECOVirtualCraftingCompletionSink.java) | Accept virtual completion counts, not necessarily finish the whole job |
| [ECOCraftingProgressSink](../src/main/java/cn/dancingsnow/neoecoae/api/me/progress/ECOCraftingProgressSink.java) | Report completed work without delivering resources |
| [ECOCraftingProgressView](../src/main/java/cn/dancingsnow/neoecoae/api/me/progress/ECOCraftingProgressView.java) | Read progress, elapsed time, key-type work and optional parent progress |
| [ECOProcessingStatusRegistry](../src/main/java/cn/dancingsnow/neoecoae/api/me/diagnostics/ECOProcessingStatusRegistry.java) | Register [ECOProcessingStatusReader](../src/main/java/cn/dancingsnow/neoecoae/api/me/diagnostics/ECOProcessingStatusReader.java) under a stable ID; remove with `unregister(id)` |

Do not report progress twice if the output path already recorded it. Machine readers observe without loading chunks or advancing machines; providers can expose processing targets through [ECOProcessingTargetProvider](../src/main/java/cn/dancingsnow/neoecoae/api/me/diagnostics/ECOProcessingTargetProvider.java).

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

Writable node services implement [IECOPatternStorage](../src/main/java/cn/dancingsnow/neoecoae/api/IECOPatternStorage.java); `KnownUnique` methods require proof of uniqueness. Directory hosts use [PatternStorageHost](../src/main/java/cn/dancingsnow/neoecoae/api/PatternStorageHost.java) and [AuxiliaryPatternHolder](../src/main/java/cn/dancingsnow/neoecoae/api/AuxiliaryPatternHolder.java) to expose real slots, revisions and stable content ordering. Opt into migration sourcing with `allowsPatternMigrationSource()`.

For an add-on pattern bus with its own inventory, call `IECOPatternStorageService.onPatternSlotsChanged` after updating the inventory on the server thread and before notifying preview viewers. Pass the pre-batch revision and all changed physical slots, or `{-1}` if the slot layout changed. The catalog also checks revisions for non-built-in hosts as a fallback.

Claim external candidates under an owner UUID and release claims on every exit path. Remove candidates after clearing the source. An unfinished scan can still expose usable candidates; discard old slot references after topology changes.

## Storage cells and exact amounts

Incremental listing readers track both `StorageListingVersion.neoecoae$listingVersion()` and `neoecoae$listingIdentity()`. The default identity is the source itself; replace it when a delegate, filter view or revision epoch changes, and return `UNKNOWN` when the listing cannot be versioned safely. `StorageListingDelta` retains the original key-only callback, which may return false after reporting some keys. Its new `ObjLongConsumer<AEKey>` overload reports absolute nonnegative listed amounts (zero means deletion) and must return false without calling the visitor when a complete delta is unavailable. The default bridge stages the old callback safely; a native implementation can override it to avoid that temporary collection. These cursors do not change AEKey content equality.

`ECOExactInventory.debitTransferred(key, accepted)` removes an acknowledged external delivery. Its observer callbacks run after the debit and cannot roll it back; use `debit(Map)` for a local reversible reservation instead. Idle ECO CPUs return retained inventory over bounded passes. A storage exception or invalid acceptance stops automatic return and persists the diagnostic; integrations must not resubmit work to a CPU that still owns items or reports a permanent error.

`ECOExactInventory.quantity(key)`, `snapshotQuantities()`, `debitQuantities(Map)` and `restoreQuantities(Map)` use PlannerAmount directly to avoid repeated conversion on hot paths. Existing BigInteger entry points remain available. Both use the same ledger; the long quantities in `list` are projections for AE2 compatibility.

Terminal exact-amount sources may implement `crafting.display.terminal.SparseExactAmountSource` to report only resources that the ordinary long listing cannot represent faithfully. `neoecoae$exceptionalAmount(key)` returns `null` when the ordinary listing is exact for that key, or the key is currently hidden. Sparse and ordinary queries must use identical visibility, access and restore-lock rules. When combined with `StorageListingDelta`, its version must cover exact changes even when the long projection is unchanged. Existing `ExactAmountSource` and `CombinedExactAmountSource` implementations remain valid; the latter's new three-argument listing overload accepts primitive long callbacks for faithful ordinary quantities and defaults to the original exact callback.

Register handlers with `ECOStorageCells.register(IECOCellHandler)`. `getCellInventory(stack, saveProvider)` may return null. On cell replacement or host unload, call `releaseCellInventory` so the handler saves/releases owned state. [IECOStorageCell](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IECOStorageCell.java) defines inventory behavior; [IECOStorageCellItem](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IECOStorageCellItem.java) and [IBasicECOCellItem](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IBasicECOCellItem.java) expose item capabilities.

For `ICellHost`, install exactly one valid cell; null requests removal, while `ItemStack.EMPTY` does not. Check `isItemValid/canExtractCell`, call void `setCellStack`, then re-read the slot before transferring source/old-cell ownership. Do not mutate its returned live stack. [IECOStoragePriorityHost.setStoragePriority](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IECOStoragePriorityHost.java) saves and refreshes mounts on the server.

Addon drives can implement [IECOConfigurableCellDrive](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IECOConfigurableCellDrive.java) without inheriting ECO block entities. `getCellInteractionId()` identifies one installation: regenerate it on cell replacement or reload and synchronize it through `StorageHostUI.CellEntry.atDrive(position, stack, reason, interactionId)`. `setConfiguredCellPriority` must persist and synchronize settings and refresh affected AE2 mounts. Use [`StoragePriority.mountPriority(hostPriority, cellPriority)`](../src/main/java/cn/dancingsnow/neoecoae/api/storage/StoragePriority.java) for signed, saturating int addition when mounting. The old `gui.storage.StoragePriority` class forwards to this API for binary compatibility.

To reuse the installed-cell Configure workbench, implement [IECOConfigurableCellHost](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IECOConfigurableCellHost.java) on the placed host block entity. Return itself from `getCellWorkbenchBlockEntity()` and only its current drives from `getStorageDrivesForIntegration()`. Drives implement [IECOCellWorkbenchDrive](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IECOCellWorkbenchDrive.java), extending the priority contract above and `ICellHost`. `getCellInventory()` returns the mounted inventory and `getCellStack()` must return the same live stack. `reloadCellConfiguration()` persists contents, rebuilds the handler and refreshes mounts without replacing the stack or installation UUID.

Bind `CellActions.openConfiguration` to `(pos, id) -> openCellConfiguration(player, pos, id)` and call it on the owning server thread. The shared locator and workbench validate host identity, level, formation, permissions, drive membership, installation UUID, a single cell and migration locks; addons supply the actual `isFormed/canPlayerInteract` rules. Configuration edits the installed stack directly; extraction transfers it to the cursor only after confirmed removal. The default return menu is LDLib's block UI; override `returnToCellWorkbenchHost(ServerPlayer)` for another menu. No built-in host/drive inheritance or copied workbench is needed.

Keep one [ECOStorageCellPriorities](../src/main/java/cn/dancingsnow/neoecoae/api/storage/ECOStorageCellPriorities.java) per host, supplying its current drives and an authorization predicate that checks level identity, formation, distance and player/network permissions. Every read/write rechecks membership, position, installation UUID, removal, extractability and migration/infinite-membership locks. Server operations run on the owning server thread. Built-in hosts expose the interface through `getConfigurableCellDrives()`; the existing `getStorageDrivesForIntegration()` signature remains available.

Create a [StorageCellPriorityUI](../src/main/java/cn/dancingsnow/neoecoae/gui/storage/StorageCellPriorityUI.java) for each menu. It handles the client target, per-player server selection and menu RPC:

```java
var priority = new StorageCellPriorityUI(player, cellPriorities);
var config = baseConfig.withCellActions(priority.withActions(baseConfig.cellActions()));
var root = StorageHostUI.create(config, this::getTier, this::getBlockState);
root.addChild(priority.window()); // Add at the same location on client and server.
```

`withActions` preserves the other four cell actions and replaces only `openPriority`. The 19-argument compatibility constructor of `StorageHostUI.Config` supplies `CellActions.NONE`, leaving all five actions empty; use `withCellActions` to enable them explicitly. Custom menus/packets can reuse `ECOStorageCellPriorities.select/getSelectedPriority/setPriority/changePriority` and call `clear(player)` when a selection is no longer needed.

`ECOBigIntegerStorage.insert(storage, key, amount, mode, source)` returns the **inserted amount**, not the remainder. Within long it uses normal AE2 insertion. Beyond long it prefers exact storage; otherwise it attempts one `Long.MAX_VALUE` segment without looping. Exact implementations must return an amount between zero and the offered total.

| Optional capability | Requirement |
| --- | --- |
| [IECOStorageMigrationCell](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IECOStorageMigrationCell.java) | Reliable emptiness and read-only legacy receipt reconciliation; existing migration methods remain ABI-compatible |
| [IECOBulkMarkableCellItem](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IECOBulkMarkableCellItem.java) | Enables the marking UI, without registering a backend |
| [IECOBulkDisplayCell](../src/main/java/cn/dancingsnow/neoecoae/api/storage/IECOBulkDisplayCell.java) | Exposes the complete compression chain and effective display cutoff |
| [INativeMEStorageRestrictedItem](../src/main/java/cn/dancingsnow/neoecoae/api/storage/INativeMEStorageRestrictedItem.java) | Defaults to rejecting native ME drive/chest insertion; false resumes normal validation, not guaranteed acceptance |

Native restrictions do not remove existing cells, affect other mods' drives or supply ECO storage. Counting a cell toward infinite mode requires explicit eligibility and a reliable, read-only emptiness check.

Infinite mode is a host condition, not an item state. The host calls `IECOCellHandler.isEmptyInfiniteCandidate` without claiming a native inventory or creating/upgrading the item identity; a cell whose contents cannot be verified must return false. `onCellInstalled` is a separate hook for a real slot installation or load, where a backend may retain its native ownership. Domains do not migrate disk contents. A cached domain view may be revoked at any time; a revoked view exposes no inventory, including exact and incremental listings.

## Addon extension registration

Query these feature names with `ECOAddonApi.supports(name)`:

| Feature | Entry point | Capability |
| --- | --- | --- |
| `power_profiles` | [ECOPowerProfiles](../src/main/java/cn/dancingsnow/neoecoae/api/power/ECOPowerProfiles.java) | Host, part and cell idle power |
| `multiblock_definitions` | [ECOMultiblockDefinitions](../src/main/java/cn/dancingsnow/neoecoae/api/multiblock/ECOMultiblockDefinitions.java) | Build definitions by host kind |
| `multiblock_parts` | [ECOMultiblockParts](../src/main/java/cn/dancingsnow/neoecoae/api/multiblock/ECOMultiblockParts.java) | Part roles, drive rows and ordering |
| `multiblock_requirements` | [ECOMultiblockRequirements](../src/main/java/cn/dancingsnow/neoecoae/api/multiblock/ECOMultiblockRequirements.java) | Alternative blocks for structure slots |
| `multiblock_replacement` | [ECOMultiblockReplacement](../src/main/java/cn/dancingsnow/neoecoae/api/multiblock/ECOMultiblockReplacement.java) | Replace real system blocks over multiple ticks without intermediate formation |
| `computation_cells` | [ECOComputationCells](../src/main/java/cn/dancingsnow/neoecoae/api/computation/ECOComputationCells.java) | Independent computation items and per-stack capacity |
| `host_cable_models` | [ECOComputationModels](../src/main/java/cn/dancingsnow/neoecoae/api/ECOComputationModels.java) | Models by tier and host |
| `tier_features` | [IECOTier.supportsFeature](../src/main/java/cn/dancingsnow/neoecoae/api/IECOTier.java) | Switch, virtual crafting and infinite storage eligibility |
| `tier_values` | [ECOTierValueProfiles](../src/main/java/cn/dancingsnow/neoecoae/api/ECOTierValueProfiles.java) | Replace built-in L4/L6/L9 tier numbers |
| `storage_channel_displays` | [ECOStorageChannelDisplays](../src/main/java/cn/dancingsnow/neoecoae/api/storage/ECOStorageChannelDisplays.java) | Storage channel names, icons and aliases |
| `native_me_storage_restrictions` | [INativeMEStorageRestrictedItem](../src/main/java/cn/dancingsnow/neoecoae/api/storage/INativeMEStorageRestrictedItem.java) | Native ME drive/chest insertion restrictions |
| `workstation_adapters` | [ECOWorkstationRecipeAdapters](../src/main/java/cn/dancingsnow/neoecoae/api/workstation/ECOWorkstationRecipeAdapters.java) | Complete external recipe conversion |
| `workstation_modules` | [ECOWorkstationModules](../src/main/java/cn/dancingsnow/neoecoae/api/workstation/ECOWorkstationModules.java) | Module cards, source types and appearance |

[ECOExtensionRegistry](../src/main/java/cn/dancingsnow/neoecoae/api/extension/ECOExtensionRegistry.java) sorts by descending priority, then ID. Duplicate IDs throw; unregister before replacing your entry. `entries()` is immutable and successful registration/removal advances `revision()`. This ordering does not apply to every legacy registry, including parallel adapters.

Power callbacks return total AE/t. Zero is valid; negative, NaN and infinity are invalid. Scale `context.defaultPower()` when needed and refresh changed hosts through `NEBlockEntity.refreshIdlePower()`. This controls idle power only.

Tier value providers receive a built-in tier and its default [ECOTierValues](../src/main/java/cn/dancingsnow/neoecoae/api/ECOTierValues.java) and return the complete replacement (use `withCpuThreads` and friends for single fields), or null to delegate. They cover crafting parallel, overclocked parallel, CPU accelerators, threads, crystal-array bytes and the default component idle power; storage-cell bytes and energy-cell capacity are fixed when the item or block entity is created and are not covered. Register on both logical sides during setup and keep results a pure function of the arguments: thread counts size a threading core's CPU slots, loaded cores keep their size, and saved jobs beyond a reduced count are not restored. `ECOTier.getDefaultValues()` returns the built-in numbers. Custom `IECOTier` implementations return their own getters and bypass providers.

Build definitions resolve through the registry, `IECOTier.getBuildDefinition(kind)`, then built-ins; kinds separate computation/crafting/storage. Actual formation uses `NEBlockEntity.registerCalculatorFactory(type, factory)`: a build preview alone supplies no formation logic. [ECOMultiblockRequirement](../src/main/java/cn/dancingsnow/neoecoae/api/multiblock/ECOMultiblockRequirement.java) describes default/alternative states, transformed together for rotation/mirroring and checked again before placement. `Context.level` may be null.

Roles provide classification/ordering, not execution backends; cores and drives still require compatible entities/calculators. `IECOComputationCellItem` reports nonnegative bytes per actual stack; adapt external Items without caching dynamic capacity by Item. `IECOTier.supportsFeature(ECOFeature)` declares eligibility without bypassing physical, material or recovery requirements.

`ECOStorageChannelDisplays.Display` aliases merge display channels, never distinct AEKey inventories. Names, colors and texture IDs travel in server snapshots; statistics stay exact. Icons/bars use separate 8×8 images with bar borders.
### Staged multiblock replacement

On the server thread, call `ECOMultiblockReplacement.begin(level, hostPos, targetFootprint, 100)` before changing any blocks. Supply the entire destination footprint, including reused parts. The session adds the host and old cluster members, rejects unloaded or overlapping positions, holds their chunks, and detaches the old cluster without clearing the formed appearance. ECO suspends its built-in system hosts and formation checks only for the reserved positions; ordinary construction is unaffected elsewhere.

Keep the returned `Session` across ticks. For each step use `session.replace(pos, expectedState, displayState)` and handle `false` before advancing. ECO writes the exact supplied state with regular placement/removal callbacks; choose the formed, orientation and visibility properties for the replacement, and synchronize any addon-owned renderer state yourself. The session does not protect against player edits, move inventories or jobs, charge items, or implement refunds. If you override host ticks, appearance methods or calculators, check `ECOMultiblockReplacement.isActive(level, pos)` before running your own logic, including appearance writes after `super.updateState(...)`. Do not set the host's `buildInProgress` flag for the session.

After the last step, call `session.close()` to release the positions and request one rebuild from the current host. Timeout (1–1200 server ticks) also closes the session; check `session.isOpen()` before continuing a deferred task. Closing never rolls back blocks; if the resulting structure is incomplete, loaded ECO parts that did not rejoin a cluster refresh to their unformed appearance. Shutdown or level unload discards the runtime session. To support restart, persist the migration and its resource custody in the addon, then open a fresh session before resuming writes.

### Workstation recipes and modules

`ECOLargeIntegratedWorkingStationBlockEntity.getCluster()` returns `null` when the structure is dismantled or disconnected; addon callers must retain their null checks. The legacy public methods `getSelectedTierText/getTemperatureText/getEnergyText/getRecipeText/returnStoredInputs` are deprecated since 21.2.15, with their signatures and behavior retained and no removal planned. New panels should use the corresponding data from `getCoolingTierText/getTemperatureKelvin/getAECurrentPower/getAEMaxPower/getTask`. Since 21.3.1 the workstation temperature runs in kelvin (273.15 K idle floor; the overheat latch is 373.15 K on EASY and 398.15 K on MEDIUM, read it from `LargeWorkstationThermal.overheatTemperature()`): `getTemperatureKelvin()` returns it directly, while `getTemperature()` is deprecated and keeps returning a 0–100 scale for addon binaries, where 100 is the latch of the active difficulty. `ECOLargeIntegratedWorkingStationInputHatchBlockEntity.getTargetTemperature()/setTargetTemperature(double)` now use kelvin as well. There is no general replacement for `returnStoredInputs`: legacy callers must run it on the owning server thread and retain any resources the network rejects for a later recovery attempt.

`ECOWorkstationRecipeAdapters.register(id, priority, sourceRecipeType, adapter)` preserves source ID/type, inputs, outputs, time, AE/FE costs and extra resources. Disable recipes that cannot be represented accurately instead of omitting costs. `LargeWorkstationRecipe.processing(ticks, feEnergy, feAlternative)` specifies time/FE; `energy()` is the AE budget. Nonzero AE and FE with alternative false require both; true makes them alternatives. FE-only recipes set AE to zero.

`isFePreferred()` reads the controller's saved supply priority; `togglePowerPriority()` changes it on the owning server thread. A payment uses the preferred source first and combines the remainder with the other source at AE2's configured conversion rate. Independent AE and FE budgets are added, while an alternative recipe selects one budget at acceptance. Changing priority never reprices an accepted batch. `NEIntegratedWorkingStationCluster.getInputHatch()` remains the ordinary lower inlet; `getSmartCoolingController()` returns the optional upper component directly behind the controller. Both may be present and both getters may return `null`.

`ECOWorkstationModules.Module` supplies stable ID, card, source types, names and optional appearance. Read `getInstalledModuleId/getInstalledModuleDescription`; the legacy enum's `OTHER` cannot distinguish custom modules. Icons are 15×15, circuit images 28×28; provide complete north-facing controller models.

[LargeWorkstationRecipes](../src/main/java/cn/dancingsnow/neoecoae/recipe/LargeWorkstationRecipes.java) `getAll` returns display representatives, `getGroups/getGroup` exposes groups and `getAvailable(level, moduleId)` returns legal card-specific variants. `availableVariants(moduleId)` retains original batch sizes/costs. Persist the actual variant ID returned by `findScaled`. A display representative grants no execution permissions or arbitrary smaller batches. Recipe/tag reloads and adapter/module changes invalidate relevant caches.

### Large integrated workstation coolants

Supply a `neoecoae:cooling` recipe with a positive integer `max_overclock`. The input hatch and smart cooling controller match fluids and tags. The highest matching tier wins, with recipe order breaking ties.

| Optional field | Effect |
| --- | --- |
| `workstation_cooling_rate` | Base cooling in K/s at 100 mB per tick. MEDIUM scales it with the temperature difference. |
| `workstation_parallelism` | Positive integer batch limit in NONE mode with both overclocking and active cooling enabled. |

Each missing or zero field defaults independently to linear interpolation between tiers 0 (0 K/s, 256), 2 (0.1, 16,384), 6 (0.3, 65,536) and 9 (0.6, 262,144). Higher tiers inherit tier 9 defaults. Tier 0 is an interpolation endpoint only. Temperature mode still derives parallelism from temperature.

For example, tier 8 defaults to 0.5 K/s and 196,608 parallel crafts. Override either value with `CoolingRecipe.builder().workstationCoolingRate(0.45).workstationParallelism(131072)`. The same fields are available in the KubeJS `neoecoae.cooling` schema.

By default only Cryotheum Solution can clear the overheat lock. Add fluid IDs with valid cooling recipes to `data/neoecoae/tags/fluid/workstation_recovery_coolants.json` to opt in. Recovery requires 300 consecutive successful cooling ticks. The virtual crafting coolant registry is independent.

### KubeJS large integrated workstation recipes

With KubeJS installed, add native recipes restricted to the large integrated workstation from `kubejs/server_scripts/`:

```js
ServerEvents.recipes(event => {
    event.recipes.neoecoae.large_integrated_working_station(10000)
        .require('2x minecraft:iron_ingot')
        .require('minecraft:redstone')
        .requireFluid(Fluid.of('minecraft:water', 1000))
        .itemOutput('minecraft:gold_ingot')
        .fluidOutput(Fluid.of('minecraft:lava', 250))
        .processingTicks(100)
        .id('kubejs:large_workstation/example')
})
```

The first argument, `energy`, is the total AE cost per recipe operation, in `0..2147483647`; `.energy(value)` overrides it. `.require(...)` appends a sized item ingredient, including item tags, with at most 12 entries. `.requireFluid(...)` sets one fluid ingredient; calling it again replaces it. `.itemOutput(...)` and `.fluidOutput(...)` each set one output. Unused inputs and outputs may be omitted; recipes should have valid inputs and outputs.

Positional arguments `(energy, inputItems, inputFluid, itemOutput, fluidOutput)` are also supported, as is a sixth `processingTicks` argument. `processingTicks` must be positive and defaults to 100. It supplies the original processing time displayed by JEI/EMI; the large workstation currently runs each batch in 1 tick. Inputs, energy and outputs follow the native recipe rules. Reload server scripts to apply changes. The existing `integrated_working_station` interface remains unchanged.

## Panels and models

A block entity with a separate crafting interface at its own position can implement `CraftingPatternMenuHost`. Return the same interface instance for decoding, validity checks and preview sync. On the server, provide an immutable layout key that changes when slot addresses become stale. Open the interface with `CraftingPatternMenu.openInterface`.

Host subclasses can override `getCraftingControllerPanelState` or `getComputationControllerPanelState` to describe their members. `isCraftingPanelVirtualMode` and `getVirtualCraftingBlockedNotice` control the crafting capacity display and its tooltip. Internal drives can supply a read-only icon with `ICellHost.getBuiltInCellForDisplay`. Storage hosts can override `hasBuiltInInfiniteComponents` to make the infinite component slot read-only.

Storage host subclasses can override `ECOStorageSystemBlockEntity#getBuiltInInfiniteComponentCount()` to declare a fixed component count. A positive count replaces the physical slot for qualification and read-only display; 64 meets the component requirement without creating items. Return the same count on the client and server. A count of zero keeps the physical slot, and this hook does not alter the drive or domain requirements.

A detached internal storage drive may count toward infinite mode while its owning host is loaded and formed. Return the actual installed stack from `getBuiltInCellForDisplay`, not a copy, and deny extraction. Use a permanently empty cell that passes the usual tier and empty-cell checks. This does not mount the internal cell as ordinary storage or include it in legacy migration.

Register custom tiers and cell types with matching IDs on both sides in synchronized registries exposed by [NERegistries.Keys](../src/main/java/cn/dancingsnow/neoecoae/all/NERegistries.java). Implement required `IECOTier` values; use `supportsComponentTier` for component compatibility and `supportsFeature` for advanced eligibility.

`IECOTier.getPanelTierName()` supplies names, `getHostMarkerTexture()` supplies markers and `getPanelAtlas(String)` replaces full atlases for that tier. Null preserves defaults. Resolution is tier atlas, global LDLib2 `ui-eco` provider, then original image. Preserve atlas dimensions and crop layout.

`IECOTier.getCraftConfirmCpuTierGlyph()` supplies a separate 13×18 CPU tier glyph for the terminal's crafting confirmation header. Its default returns null and draws nothing, so existing addons need no new implementation. For a standalone image, return `new ECOCpuTierGlyph(ResourceLocation.parse("addon:textures/gui/tier/l1.png"))`. For an atlas, use the five-argument constructor `(texture, u, v, textureWidth, textureHeight)`; the crop is always 13×18. Built-in L4/L6/L9 retain the digits at `(0,0)/(13,0)/(26,0)` in `crafting_widgets.png`. This API is independent of the 10×10 pattern returned by `getCPUOverlayTexture()` and does not fall back to the tier name. The menu synchronizes the `ECO_TIER` registry ID, with -1 meaning no ECO CPU; an addon with `getTier() == 0` can also supply its own glyph.

`IECOTier.getCraftingStatusCpuTierGlyph()` supplies a separate glyph for the active crafting CPU status page (`ComputationCpuStatusPanel`). It uses the same `ECOCpuTierGlyph` constructors and 13×18 crop described above, replacing the O in the ECO mark. The default returns null, preserving `getPanelTierName()` for addon tiers and the original digits for built-in L4/L6/L9. The status page synchronizes the selected CPU's `ECO_TIER` registry ID, resolves the tier on the client and calls this hook, so registered addon tiers with `getTier() == 0` can also supply a glyph. No custom glyph is drawn when no ECO CPU is selected or the tier cannot be resolved. This hook is independent of `getCraftConfirmCpuTierGlyph()` and does not automatically reuse the confirmation glyph.

`StorageHostActionUI.Config` retains the 13-argument constructor from 21.2.13/21.2.14 so existing addon JARs can still link. Its default `definition` supplier returns null, preserving build actions and material previews. To supply a structure scene preview, use the 14-argument constructor with a `Supplier<MultiBlockDefinition>` immediately after `previewPlan`.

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

`FluidHatchUI.createInputHatchUI(holder, host)` uses the placed block's `getDescriptionId()` as its title translation key, so addon input-hatch subclasses display their own block name in both normal and network-pull modes. The explicit title parameter of the older `createFluidHatchUI` remains available.

Register `ECOCellModels.register` and `ECOComputationModels.registerCellModel/registerCableModel` on the client. Cables support `(tier, hostBlock)` entries. Additional models returned by dynamic providers require `registerAdditionalModel` before baking. Panel providers change images, not button semantics.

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
