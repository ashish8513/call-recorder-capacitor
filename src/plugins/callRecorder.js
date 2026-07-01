import { registerPlugin } from '@capacitor/core';

/**
 * Bridge to the custom native Android plugin `CallRecorder`.
 *
 * Native methods (implemented in
 * android/app/src/main/java/com/example/callrecorder/CallRecorderPlugin.java):
 *
 *  - dial({ number })                 -> opens the system dialer (ACTION_DIAL)
 *  - call({ number })                 -> places the call (ACTION_CALL, needs CALL_PHONE)
 *  - checkPermissions()               -> { microphone, phone }
 *  - requestPermissions()             -> { microphone, phone }
 *  - startRecording()                 -> { path, startedAt }
 *  - stopRecording()                  -> { path, name, duration, size, date }
 *  - listRecordings()                 -> { recordings: [ ... ] }
 *  - play({ path })                   -> { playing: true }
 *  - stopPlayback()                   -> { playing: false }
 *  - deleteRecording({ path })        -> { deleted: true }
 *
 * The web layer never touches the filesystem directly; the native side owns
 * the app-private recordings folder and streams playback through MediaPlayer.
 */
export const CallRecorder = registerPlugin('CallRecorder');

export default CallRecorder;
