<h1 align="center">SuryaPlay</h1>

<p align="center"><strong>Your own games, running natively on your Android phone.</strong></p>

<p align="center">
  <a href="https://github.com/xyraport/SuryaPlay/releases"><img alt="Release" src="https://img.shields.io/badge/release-1.0.3-brightgreen"></a>
  <img alt="Platform" src="https://img.shields.io/badge/platform-Android%2010%2B-green">
  <a href="https://www.facebook.com/profile.php?id=61596821867735"><img alt="Facebook" src="https://img.shields.io/badge/Facebook-Xyraa-1877F2"></a>
  <a href="https://saweria.co/komarnadi"><img alt="Support me on Saweria" src="https://img.shields.io/badge/Support%20me%20on-Saweria-orange"></a>
</p>

<p>SuryaPlay is an Android game launcher and native port host. It is a modified fork of Banana Native and nxnative, created to bring supported games to Android with a phone-first interface, per-game settings, and performance-focused graphics options.</p>

<p>The current release is available on the <a href="https://github.com/xyraport/SuryaPlay/releases">Releases page</a>.</p>

<blockquote>
<p><strong>Note:</strong> SuryaPlay is in active development. It is not affiliated with Nintendo or any game publisher or developer. Android 10 (API 29) installations are permitted by this build, but Android 10 has not yet been tested on a physical device.</p>
</blockquote>

<h2>Overview</h2>

<p>SuryaPlay is not an emulator. A supported game runs its original ARM64 code directly on the phone's processor, while SuryaPlay provides the console operating-system services it requires and presents its graphics through Vulkan.</p>

<p>Shaders are translated in advance and supplied through an imported pack. This allows the phone to focus on gameplay instead of compiling shaders during play.</p>

<p>The launcher features a light, phone-first library with cover art, grouped settings, per-game profiles, a performance overlay with frame-time information, and a customizable virtual gamepad.</p>

<h2>Supported Games</h2>

<p>The following status reflects testing on the development device. Games that are not listed have not been tested and should not be assumed to work.</p>

<table>
<thead>
<tr>
<th>Game</th>
<th>Title ID</th>
<th>Status</th>
</tr>
</thead>
<tbody>
<tr>
<td>MotoGP 19</td>
<td><code>01004B800D0E8000</code></td>
<td>Playable at approximately 60 FPS. Career livery has been fixed and verified.</td>
</tr>
<tr>
<td>MotoGP 20</td>
<td><code>01001FA00FBBC000</code></td>
<td>Playable with known issues.</td>
</tr>
<tr>
<td>MotoGP 24</td>
<td><code>010040401D564000</code></td>
<td>Playable at approximately 50 FPS. Update 1.0.5 is supported, and official liveries have been verified.</td>
</tr>
<tr>
<td>Story of Seasons: Grand Bazaar</td>
<td><code>0100DAE01E4C8000</code></td>
<td>Playable at 30 FPS, the game's native frame-rate cap. Update 1.5.0 is supported.</td>
</tr>
</tbody>
</table>

<h2>Key Features</h2>

<ul>
<li>Light, phone-first launcher with a searchable game library</li>
<li>Grouped Settings interface with global and per-game options</li>
<li>Docked mode at 1920 x 1080 and handheld mode at 1280 x 720</li>
<li>Resolution scale options, available globally and per game</li>
<li>Per-game graphics profiles and frame-rate limits</li>
<li>Custom GPU driver selection, including Turnip drivers</li>
<li>Performance overlay with FPS, frame-time, GPU, CPU, battery, temperature, and RAM information</li>
<li>Customizable virtual gamepad with adjustable position, size, and opacity</li>
<li>Physical controller support</li>
<li>Per-game mod management with import, enable, disable, and ordering controls</li>
<li>Language mod support through <strong>Import Mod</strong></li>
<li>Save backup support</li>
<li>Built-in changelog and FAQ</li>
<li>Share-log function for submitting useful bug reports</li>
</ul>

<h2>System Requirements</h2>

<ul>
<li>64-bit Android phone running Android 10 (API 29) or newer</li>
<li>12 GB of RAM recommended for heavier titles</li>
<li>A legally obtained dump of a supported game that you own</li>
<li>A game pack prepared on a PC, or a supported dump folder or <code>.nup</code> file</li>
<li>Sufficient free storage for the game and its imported pack</li>
</ul>

<p>Android 10 support is new and has not yet been verified on a physical Android 10 device.</p>

<h2>Tested Device</h2>

<table>
<thead>
<tr>
<th>Device</th>
<th>Processor and GPU</th>
<th>Drivers</th>
</tr>
</thead>
<tbody>
<tr>
<td>Redmi Turbo 3 / Poco F6</td>
<td>Snapdragon 8s Gen 3, Adreno 735</td>
<td>Turnip and system Adreno driver</td>
</tr>
</tbody>
</table>

<p>Other ARM64 Android phones may work, but compatibility is not guaranteed until tested.</p>

<h2>Your Games</h2>

<p>SuryaPlay does not include any games. You must provide a dump of a game that you legally own.</p>

<p>This project does not provide game files, updates, DLC, encryption keys, or firmware, and it does not link to sources for them. Saved data is stored separately for each title in the application's storage.</p>

<h2>Getting Started</h2>

<ol>
<li>Download and install the SuryaPlay APK from the Releases page.</li>
<li>When updating, install the new APK over the existing version. Do not uninstall SuryaPlay first, as doing so may remove your library, imported packs, and saved data.</li>
<li>Open SuryaPlay and select <strong>Add game</strong>.</li>
<li>Select <strong>Import pack</strong> and choose a pack prepared on your PC, or add a supported dump folder or <code>.nup</code> file.</li>
<li>Wait until the game is marked <strong>Ready</strong>, then select it to start playing.</li>
<li>To use a language mod, import it through <strong>Import Mod</strong> and keep the in-game language set to the language replaced by the mod.</li>
</ol>

<h2>Recommended Settings</h2>

<p><strong>Console mode:</strong> Docked mode renders at 1920 x 1080, while handheld mode renders at 1280 x 720. This can be configured globally or individually for each game.</p>

<p><strong>Resolution scale:</strong> This setting multiplies the game's rendering resolution. Lowering it is usually the most effective first step when a game is too demanding.</p>

<p><strong>Graphics profile:</strong> Per-game graphics options are available from each game's settings page.</p>

<p><strong>Frame-rate limit:</strong> A stable frame rate generally provides a better experience than an unstable higher frame rate. Some games impose their own limit; Story of Seasons: Grand Bazaar is capped at 30 FPS by the game itself.</p>

<p><strong>GPU driver:</strong> A custom driver can be selected for each game. If the system driver produces graphical problems, try Turnip. If Turnip causes problems, try the system driver.</p>

<p><strong>Performance overlay:</strong> The overlay can be enabled, disabled, moved, and reset from Settings.</p>

<p><strong>Share log:</strong> Use this option when reporting a problem so that the report includes useful diagnostic information.</p>

<h2>Known Issues</h2>

<ul>
<li>Fullscreen mode is not working yet.</li>
<li>Cheats are not active in-game yet.</li>
<li>Story of Seasons: Grand Bazaar may flicker or display graphical artifacts when using the Qualcomm or system driver. A Turnip driver is recommended.</li>
<li>Story of Seasons: Grand Bazaar DLC is not included yet.</li>
<li>Story of Seasons: Grand Bazaar is limited to 30 FPS by the game itself. Increasing the frame-rate setting will not exceed this limit.</li>
<li>In MotoGP 20, the Career rider suit may render black, although the motorcycle livery is displayed correctly.</li>
<li>In MotoGP 20, faces may appear pale during the pre-race scene but appear normal during the race.</li>
<li>MotoGP 20 performance may fall to approximately 20-27 FPS during races, around 7 FPS in the pit area, and lower when the rider falls.</li>
<li>MotoGP 20 currently renders at 1280 x 720, and a wider fullscreen presentation is not available.</li>
<li>The MotoGP 20 game name may display corrupted characters in the library.</li>
<li>Custom Career suits in MotoGP 24 may render with noise or appear black or grey.</li>
<li>Preparing a pack directly on the phone is not reliable yet. Preparing the pack on a PC and using <strong>Import pack</strong> is the supported method.</li>
</ul>

<h2>Frequently Asked Questions</h2>

<p><strong>Is SuryaPlay an emulator?</strong></p>
<p>No. The game's original code runs natively on the phone. SuryaPlay provides the operating-system services and Vulkan graphics layer required by the game.</p>

<p><strong>Where can I obtain games or keys?</strong></p>
<p>SuryaPlay does not provide games, keys, firmware, or links to them. You must use a dump of a game that you legally own. Requests for game files or keys will be closed.</p>

<p><strong>Why is Story of Seasons: Grand Bazaar limited to 30 FPS?</strong></p>
<p>The game has a native 30 FPS cap. Increasing SuryaPlay's frame-rate setting cannot exceed the limit imposed by the game.</p>

<p><strong>Why does Story of Seasons: Grand Bazaar flicker?</strong></p>
<p>This is a known issue when using the Qualcomm or system driver. A Turnip driver is recommended for the best experience.</p>

<p><strong>Why is MotoGP 20 slower than MotoGP 19?</strong></p>
<p>MotoGP 20 places a heavier load on the host. Its current light graphics profile provides the best available balance between performance and visual quality.</p>

<p><strong>Why is the Career suit black in MotoGP 20?</strong></p>
<p>This is a known issue and remains under investigation. The equivalent issue in MotoGP 19 has been fixed.</p>

<p><strong>Can I prepare a game pack on my phone?</strong></p>
<p>This is not reliable yet. Prepare the pack on a PC, then transfer and import it using <strong>Import pack</strong>.</p>

<p><strong>What if my game is not listed?</strong></p>
<p>The game has not been tested. Support is added through individual game profiles, so an unlisted title should not be assumed to work.</p>

<p><strong>My phone is Vulkan 1.1. Can I play?</strong></p>
<p>The host still needs a Vulkan 1.3 or newer driver. A phone whose system driver is Vulkan 1.1 can work when a compatible custom driver, such as Turnip for a supported Adreno GPU, is selected. Version 1.0.2 blocked these phones by checking only the system version; 1.0.3 checks the driver that will actually run the game. Without a compatible Vulkan 1.3 driver, the readiness check will explain what is missing.</p>

<p><strong>How should I update SuryaPlay?</strong></p>
<p>Install the new APK over the existing app. Do not uninstall SuryaPlay first, so the library, imported packs, settings and saves stay in place.</p>

<p><strong>A game says No pack. What should I check?</strong></p>
<p>No pack means SuryaPlay cannot read <code>pack.tsv</code> from the recorded folder. After reinstalling the app, check Android All files access first, then check that the pack folder still exists. Do not delete or re-import a complete pack before checking access and its path.</p>
<h2>Building from Source</h2>

<p>Building SuryaPlay requires JDK 21, the Android SDK and NDK, and the packer stage supplied through <code>-PnxPackStage</code>. Gradle must be run from the <code>android/app</code> directory.</p>

<pre><code>cd android\app
.\gradlew.bat assembleDebug "-PnxPackStage=&lt;path-to-stage&gt;" "-PnxGames=01004B800D0E8000,01001FA00FBBC000,010040401D564000,0100DAE01E4C8000" "-PnxVersion=1.0.3" "-PnxVersionCode=103"</code></pre>

<p>The <code>-PnxGames</code> property lists the title IDs compiled into the APK, with one host library created for each game. In PowerShell, quote this value and the version properties to prevent them from being split into separate arguments.</p>

<p>The current version is 1.0.3, with version code 103.</p>

<p>Release builds should be signed with your own keystore, stored outside the repository. Never commit a keystore or its passwords.</p>

<h2>Contributing</h2>

<p>Useful bug reports should include a shared log, the exact game title and version, the device model, and the GPU driver being used.</p>

<p>Contributions involving new game profiles, host fixes, and launcher improvements are welcome. Per-game values should remain in the relevant game profile rather than being added directly to the code. Please read <code>CONTRIBUTING.md</code> before submitting changes.</p>

<h2>Credits and License</h2>

<p>SuryaPlay is a modified fork of the nxnative and Banana Native codebase. nxnative was created by seedds, and Banana Native was created by moceure and its contributors. Upstream copyright notices remain intact.</p>

<p>The Android APK as a whole is distributed under GPL-3.0-or-later because it contains GPL-3.0-or-later components, including the LSFG frame-generation port and the shader translator library. The original nxnative files retain their MIT license.</p>

<p>See <code>LICENSE</code>, <code>android/NOTICE.md</code>, and <code>THIRD_PARTY_NOTICES.md</code> for the complete licensing terms and third-party credits.</p>

<p>The bundled Chakra Petch and Orbitron fonts are distributed under the SIL Open Font License 1.1.</p>

<h2>Disclaimer</h2>

<p>SuryaPlay is an unofficial and independent project. It is not affiliated with, endorsed by, or connected to Nintendo, Milestone, Marvelous, or the owners of MotoGP, Story of Seasons, or any other game.</p>

<p>Game names are used only to describe compatibility. No game logos or artwork are included.</p>
