# The virtual machine that builds and tests the app (2026-12-31)
How it was set up, so that it can be done again. Everything here is for the virtual machine (Ubuntu 24.04), never for Adam's computer itself. After a reset of the machine, or on a new one, do these in order.

1. **Java and tools:** `sudo apt-get install openjdk-25-jdk-headless weston xwayland mesa-utils vulkan-tools`.
2. **Android SDK** in `~/Android/Sdk`: the command-line tools from Google's repository (check the SHA-1 in `repository2-3.xml`), then `sdkmanager "platform-tools" "platforms;android-37.0" "build-tools;36.0.0" "emulator" "system-images;android-37.0;google_apis;x86_64"`.
3. **Rights:** `sudo usermod -aG kvm,render,video tester`, then restart the machine.
4. **`~/.gradle/gradle.properties`:** `org.gradle.workers.max=12`, `testForks=8`, `METEOGATE_API_KEY=placeholder`. Each test process takes 0.6 GB at first and later 1.2 to 3 GB: 12 of them do not fit into 20 GB.
5. **Robolectric's Android file** in `~/.m2`, as the step "Fetch the Android jar for Robolectric" in `.github/workflows/ci.yml` does it, before several processes ask for it at once.
6. **The emulator:** `avdmanager create avd -n weather -k "system-images;android-37.0;google_apis;x86_64" -d pixel_8`; in its `config.ini` `hw.ramSize=4096`, `hw.cpu.ncore=4`, `disk.dataPartition.size=6G`. Then copy `phone` from here to `~/.local/bin/`.
7. **The graphics card:** `GPU.md`. The part on Adam's computer (a newer QEMU and the switch in the start script) is his; without it the emulator draws in software.

## A real phone over Wi-Fi
Adam turns on Wireless debugging and types the addresses and the code. Once for each phone `adb pair ADDRESS:PORT CODE`, while the pairing window is open; then `adb connect ADDRESS:PORT` with the port of the main screen, which changes. With more than one device name it: `adb -s ADDRESS:PORT install -r app/build/outputs/apk/debug/app-debug.apk`. Install and test only this app there. No address of his network goes into this repository.

## Memory
The machine has 20 of the 30 GB of Adam's computer and gives none back until it is stopped. Run one heavy thing at a time here, and stop a test run when less than about 1 GB is free. Before a release build on his computer he runs `claudecode --stop`.
