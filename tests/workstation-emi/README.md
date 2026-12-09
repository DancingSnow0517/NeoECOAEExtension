# Workstation EMI transfer regression

Build the optional test mod and patched Neo ECO on the 21.3.1 checkout.

```powershell
.\gradlew.bat -I tests/workstation-emi/test-mod.gradle jar workstationEmiTestJar '-Pae2_version=19.2.20' '-Pemi_version=1.1.24+1.21.1' '-Pae2lt_local_jar=<absolute path to ae2lt-2.1.4-beta3.jar>'
```

In a separate Minecraft 1.21.1 NeoForge client profile, use the two JARs from `build/libs`, AE2 19.2.20, EMI 1.1.24, Lightning Tech 2.1.4-beta3 and their dependencies. Start the client with the JVM argument `-Dworkstation.emi.test=true`. The fixture creates a new singleplayer world from the title screen.

The fixture uses EMI’s fill handler and the AE2 pattern encoding terminal. It installs the resulting pattern in a formed workstation bus, checks the crafting service advertises it, and submits a one-unit job to a crafting CPU. The network starts with four EHV, the three required item ingredients, and zero finished components. It also checks each voltage tier and the keys and quantities from an ordinary item/fluid recipe transfer.

On success the client logs `WORKSTATION TEST PASS: one component delivered, EHV 4 -> 0` and exits.
