# ElytraSwap 2.0.0

Target configuration: Minecraft 26.3, Fabric Loader 0.20.1, Java 25.

## Build using GitHub Actions (Windows users do not need to install Java or Gradle locally)

1. Create a new GitHub repository named `ElytraSwap`.
2. Extract this ZIP on your PC.
3. Upload the CONTENTS of this folder to the repository root (not the enclosing folder itself). Make sure `.github/workflows/build.yml` is included.
4. Open the repository's **Actions** tab.
5. If prompted, enable GitHub Actions.
6. Select **Build ElytraSwap** and click **Run workflow** (or push a commit to `main` to trigger it).
7. Wait for the workflow to finish. Open the successful run and download the `ElytraSwap-2.0.0` artifact.
8. Extract the downloaded artifact. The `.jar` inside `build/libs` is the mod file. Put it in your Minecraft `mods` folder together with Fabric API.

## Important build note
This project is reconstructed from the provided Java source and original JAR metadata. It has not yet been compiled or tested in-game. The build workflow will reveal whether the selected Fabric API/Minecraft dependency coordinates and source APIs match the 26.3 toolchain. If the build fails, share the Actions error log so the project can be corrected.
