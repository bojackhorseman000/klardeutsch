// Android-only implementation of the subset of Web Speech used by KlarDeutsch.
(() => {
  let sequence = 0;
  let current = null;
  window.KlarDeutschUtterance = class {
    constructor(text) { this.text = String(text); this.rate = 1; this.pitch = 1; }
  };
  window.KlarDeutschSpeech = {
    get speaking() { return current !== null; },
    getVoices() { return [{ lang: 'de-DE', name: 'Android Deutsch' }]; },
    cancel() { current = null; AndroidBridge.stopSpeech(); },
    speak(utterance) {
      const id = ++sequence;
      current = { id, utterance };
      try { AndroidBridge.speak(utterance.text, Number(utterance.rate) || 1, id); }
      catch (e) { window.__nativeSpeechDone(id, false); }
    }
  };
  window.__nativeSpeechDone = (id, ok) => {
    if (!current || current.id !== id) return;
    const utterance = current.utterance;
    current = null;
    const callback = ok ? utterance.onend : utterance.onerror;
    if (typeof callback === 'function') callback();
  };
})();
