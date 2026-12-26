package cn.dancingsnow.neoecoae.block.entity;

import cn.dancingsnow.neoecoae.block.entity.storage.EcoDriveBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.storage.StorageMemberBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.storage.EcoEnergyCellBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.storage.EcoStorageSystemBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.storage.EcoStorageInterfaceBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeWorkstationMemberBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeWorkstationCasingBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.workstation.IntegratedWorkingStationBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeWorkstationInterfaceBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeWorkstationInputHatchBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeWorkstationOutputHatchBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeWorkstationSmartCoolingBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeIntegratedWorkingStationBlockEntity;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.dancingsnow.neoecoae.integration.ldlib2.NeoECOAELDLibPlugin;
import com.lowdragmc.lowdraglib2.syncdata.AccessorRegistries;
import com.lowdragmc.lowdraglib2.syncdata.IManaged;
import com.lowdragmc.lowdraglib2.syncdata.field.ManagedFieldHolder;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Verifies that every managed BlockEntity class resolves a valid LDLib2 {@link ManagedFieldHolder}
 * and that every {@code @Persisted} / {@code @DescSynced} field has a registered accessor.
 */
class ManagedSyncSchemaTest {
    @BeforeAll
    static void initAccessors() {
        AccessorRegistries.init();
        new NeoECOAELDLibPlugin().onLoad();
    }

    @Test
    void allManagedBlockEntitiesResolveValidFieldHolders() {
        List<Class<? extends IManaged>> classes = List.of(
            StorageMemberBlockEntity.class,
            EcoDriveBlockEntity.class,
            EcoEnergyCellBlockEntity.class,
            EcoStorageInterfaceBlockEntity.class,
            EcoStorageSystemBlockEntity.class,
            IntegratedWorkingStationBlockEntity.class,
            LargeIntegratedWorkingStationBlockEntity.class,
            LargeWorkstationMemberBlockEntity.class,
            LargeWorkstationCasingBlockEntity.class,
            LargeWorkstationInputHatchBlockEntity.class,
            LargeWorkstationOutputHatchBlockEntity.class,
            LargeWorkstationInterfaceBlockEntity.class,
            LargeWorkstationSmartCoolingBlockEntity.class
        );

        for (Class<? extends IManaged> clazz : classes) {
            ManagedFieldHolder holder = ManagedFieldHolder.ofCache(clazz);
            assertNotNull(holder, "Expected ManagedFieldHolder for " + clazz.getSimpleName());
            assertTrue(
                holder.getFields().length > 0,
                "Expected managed @Persisted/@DescSynced fields on " + clazz.getSimpleName()
            );
        }
    }
}
