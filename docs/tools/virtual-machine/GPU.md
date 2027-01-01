# The graphics card in this machine (2026-12-31)
Adam's RX 7900 XTX is shared with the machine; his own desktop uses it at the same time. Measured after the first start:
- **Vulkan 1.4 works** for Linux programs, through Venus (Mesa 25.2.8). `vulkaninfo --summary` lists "Virtio-GPU Venus (AMD Radeon RX 7900 XTX)" and the software driver llvmpipe. Choose with `VK_DRIVER_FILES`: `/usr/share/vulkan/icd.d/virtio_icd*.json` is the card, `lvp_icd*.json` is software. vkmark, blur: 9,272 frames a second on the card, 324 in software.
- **OpenGL 4.6 and ES 3.2 work** (virgl). glmark2, terrain at 1920x1080: 405 against 8.
- **Windows:** Xvfb cannot show pictures from the card with Vulkan (vkmark: "No suitable Vulkan physical devices found"). A headless Wayland desktop on the card can: `XDG_RUNTIME_DIR=/run/user/1000 weston --backend=headless --renderer=gl --xwayland --socket=NAME &`, then `WAYLAND_DISPLAY=NAME`. Programs that draw to an image need neither.
- **Android emulator:** OpenGL on the card works (`-gpu host`, with DISPLAY from the weston above and `VK_DRIVER_FILES` on lvp). Vulkan inside Android runs in software. With Venus the emulator ends: "Failed to find memory type for ColorBuffers"; `-feature VulkanExternalMemoryMode` was ignored. `phone start|stop|status` does all this.
- The card is shared: a hang here may reach Adam's desktop. Speeds here say nothing about a phone.
- No `/dev/dri`: the machine started without the card. Adam can look at `~/vm/vermilion/gpu.txt` on his computer.
