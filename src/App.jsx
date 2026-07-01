import { useCallback, useEffect, useState } from 'react';
import { Capacitor } from '@capacitor/core';
import { CallRecorder } from './plugins/callRecorder.js';

const isNative = Capacitor.isNativePlatform();

function formatDuration(seconds) {
  const s = Math.max(0, Math.round(Number(seconds) || 0));
  const m = Math.floor(s / 60);
  const rem = s % 60;
  return `${m}:${String(rem).padStart(2, '0')}`;
}

function formatDate(epochMs) {
  if (!epochMs) return '';
  const d = new Date(Number(epochMs));
  return d.toLocaleString([], {
    day: '2-digit',
    month: 'short',
    year: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  });
}

export default function App() {
  const [phone, setPhone] = useState('');
  const [recording, setRecording] = useState(false);
  const [busy, setBusy] = useState(false);
  const [status, setStatus] = useState('');
  const [error, setError] = useState('');
  const [recordings, setRecordings] = useState([]);
  const [playingPath, setPlayingPath] = useState(null);

  const loadRecordings = useCallback(async () => {
    if (!isNative) return;
    try {
      const res = await CallRecorder.listRecordings();
      setRecordings(res?.recordings ?? []);
    } catch (e) {
      setError(e?.message || 'Could not load recordings');
    }
  }, []);

  useEffect(() => {
    if (!isNative) {
      setStatus('Run on an Android device/emulator to record calls.');
      return;
    }
    loadRecordings();

    let handle;
    const sub = CallRecorder.addListener('playbackComplete', () => {
      setPlayingPath(null);
    });
    Promise.resolve(sub).then((h) => {
      handle = h;
    });
    return () => {
      if (handle && typeof handle.remove === 'function') handle.remove();
    };
  }, [loadRecordings]);

  const ensurePermissions = useCallback(async () => {
    let perms = await CallRecorder.checkPermissions();
    if (perms.microphone !== 'granted' || perms.phone !== 'granted') {
      perms = await CallRecorder.requestPermissions();
    }
    if (perms.microphone !== 'granted') {
      throw new Error('Microphone permission is required to record.');
    }
    return perms;
  }, []);

  const handleCallAndRecord = useCallback(async () => {
    setError('');
    const number = phone.trim();
    if (!number) {
      setError('Please enter a mobile number.');
      return;
    }
    if (!isNative) {
      setError('This action only works inside the Android app.');
      return;
    }
    setBusy(true);
    try {
      await ensurePermissions();
      setStatus('Starting recorder…');
      await CallRecorder.startRecording();
      setRecording(true);
      setStatus('Recording. Opening dialer…');
      // Open the dialer with the number pre-filled. The user taps call.
      await CallRecorder.dial({ number });
    } catch (e) {
      setRecording(false);
      setError(e?.message || 'Failed to start recording.');
      setStatus('');
    } finally {
      setBusy(false);
    }
  }, [phone, ensurePermissions]);

  const handleStop = useCallback(async () => {
    setBusy(true);
    setError('');
    try {
      const res = await CallRecorder.stopRecording();
      setStatus(res?.name ? `Saved: ${res.name}` : 'Recording saved.');
    } catch (e) {
      setError(e?.message || 'Failed to stop recording.');
    } finally {
      setRecording(false);
      setBusy(false);
      loadRecordings();
    }
  }, [loadRecordings]);

  const handlePlay = useCallback(
    async (path) => {
      setError('');
      try {
        if (playingPath === path) {
          await CallRecorder.stopPlayback();
          setPlayingPath(null);
        } else {
          await CallRecorder.play({ path });
          setPlayingPath(path);
        }
      } catch (e) {
        setError(e?.message || 'Playback failed.');
        setPlayingPath(null);
      }
    },
    [playingPath]
  );

  const handleDelete = useCallback(
    async (path) => {
      setError('');
      try {
        if (playingPath === path) {
          await CallRecorder.stopPlayback();
          setPlayingPath(null);
        }
        await CallRecorder.deleteRecording({ path });
        loadRecordings();
      } catch (e) {
        setError(e?.message || 'Delete failed.');
      }
    },
    [playingPath, loadRecordings]
  );

  return (
    <div className="app">
      <header className="app__header">
        <h1>Call Recorder</h1>
        <p className="app__subtitle">Record calls &amp; play them back</p>
      </header>

      <main className="card">
        <label className="field">
          <span className="field__label">Mobile Number</span>
          <input
            className="field__input"
            type="tel"
            inputMode="tel"
            placeholder="Enter mobile number"
            value={phone}
            onChange={(e) => setPhone(e.target.value)}
            autoComplete="off"
          />
        </label>

        <button
          className="btn btn--primary"
          onClick={handleCallAndRecord}
          disabled={busy || recording}
        >
          Call &amp; Record
        </button>

        {status && !error && <div className="status">{status}</div>}
        {error && <div className="status status--error">{error}</div>}

        {recording && (
          <div className="rec-indicator">
            <span className="rec-indicator__dot" />
            <span>Recording…</span>
            <button className="btn btn--stop" onClick={handleStop} disabled={busy}>
              Stop
            </button>
          </div>
        )}

        <section className="recordings">
          <h2 className="recordings__title">Recording</h2>
          <div className="recordings__head">
            <span>Date / Duration</span>
            <span>Play</span>
          </div>

          <ul className="recordings__list">
            {recordings.map((r) => (
              <li className="rec-item" key={r.path}>
                <div className="rec-item__meta">
                  <span className="rec-item__date">{formatDate(r.date)}</span>
                  <span className="rec-item__sub">
                    {formatDuration(r.duration)} · {(Number(r.size || 0) / 1024).toFixed(0)} KB
                  </span>
                </div>
                <div className="rec-item__actions">
                  <button
                    className="icon-btn"
                    onClick={() => handlePlay(r.path)}
                    aria-label={playingPath === r.path ? 'Stop' : 'Play'}
                  >
                    {playingPath === r.path ? '■' : '▶'}
                  </button>
                  <button
                    className="icon-btn icon-btn--ghost"
                    onClick={() => handleDelete(r.path)}
                    aria-label="Delete"
                  >
                    ✕
                  </button>
                </div>
              </li>
            ))}
          </ul>

          {recordings.length === 0 && (
            <p className="recordings__empty">No recordings yet.</p>
          )}
        </section>
      </main>
    </div>
  );
}
