# Hardware scene profile

`SceneProfile` measures one stationary camera in an existing save on real hardware, with the
player's own launcher, mods, resource packs and shader settings. It is active only when the
client is started with `-Dvandorlabs.reprolab=DIR -Dvandorlabs.sceneProfile=true`.

## Sequence

1. Opens the save named by `vandorlabs.sceneProfileSave`, moves the player to
   `vandorlabs.sceneProfileCamera` (`x,y,z,yaw,pitch`) as a spectator and holds world time at
   `vandorlabs.sceneProfileTime` (default 1000) with clear weather and no mob spawning.
2. Disables vsync, the frame cap and the GUI for the session only. Render distance stays at
   the player's setting unless `vandorlabs.sceneProfileRenderDistance` is set.
3. Waits until every chunk inside the render distance is loaded, no chunk updates are pending
   for five seconds and at least `vandorlabs.sceneProfileSettleSeconds` (20) have passed.
   It prints `scene-profile settled pid=N` so an external profiler can attach.
4. After a lead of `vandorlabs.sceneProfileLeadSeconds` (6), records natural frame intervals
   (no `glFinish`) for `vandorlabs.sceneProfileSeconds` (45), plus GPU frame time from
   timestamp queries, render-thread CPU time and allocation.
5. Times every non-vanilla tile renderer for `vandorlabs.sceneProfileTimingSeconds` (20).
   Vandor Labs tiles are reported per block, because one tile class serves many blocks.
6. Ablates the costliest Vandor Labs renderers, then all Vandor Labs and all modded tile
   renderers, in alternating rendered/omitted windows of `vandorlabs.sceneProfileAblateSeconds`.
7. Writes `scene-profile-LABEL.txt` and a screenshot to the reprolab directory and exits.

`vandorlabs.sceneProfileRenderer` (a substring of `GL_RENDERER`) and
`vandorlabs.sceneProfileMinWidth` stop the run immediately on the wrong GPU or window size.
On hybrid-GPU laptops, select the high-performance GPU for the exact Java executable the
launcher starts.

## Running

Use a disposable launcher instance and an empty reprolab output directory.
`profile_scene.py` restores a pristine save and the instance option files, installs the test
JAR as the only Vandor Labs JAR, starts the launcher, attaches Java Flight Recorder with
`jcmd` once the scene has settled, and collects the report, screenshot, recording and a
`JfrSceneSummary` breakdown. It stops the client and saves a thread dump when the log is
silent for `--stall` seconds or the run exceeds `--timeout`. JFR needs a Java 8 runtime of
8u262 or later. Run profiles sequentially and do not build while one is sampling.

Compare runs only with the same save, camera, window size, graphics settings and GPU; the
report records render distance, display size and `GL_RENDERER` for that purpose.
