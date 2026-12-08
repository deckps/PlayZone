# Homebrew installation (experimental)

Uses a local HTTP session and the GoldHEN/BGFT callback protocol, independently of the Mocha and FTP paths. Only packages uploaded with redistribution authorization via AdminDK are accepted. Keep Decks open during transfer. No installation completion is asserted by the sender.

Protocol reference: https://github.com/Loopayeh/pkg-sender/blob/dd41438b4912298dd467cbbf5c9cb282045da53d/LoopDPI.Core/Ps4Installer.cs (MIT, copyright 2026 Loopayeh). Payload upstream: https://github.com/marcussacana/DirectPackageInstaller (GPL-3.0). The external payload is not bundled in the APK; its pinned upstream binary is fetched and verified at runtime when the user requests installation. See the upstream repositories for source and licenses. No claim of firmware compatibility until verified on hardware.
