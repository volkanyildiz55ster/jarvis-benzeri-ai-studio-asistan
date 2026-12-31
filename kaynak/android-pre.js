/* ---------- Android köprüsü: tarayıcıda olmayan parçaları telefonun kendisinden sağlar ---------- */
const N = window.JarvisNative; let nSeq = 0; const nRec = new Map(), nSay = new Map();
if (N.canHear()) window.SpeechRecognition = class {
  start() { this.id = ++nSeq; nRec.set(this.id, this); N.listen(this.id, !!this.continuous); }
  stop() { N.finish(); }
  abort() { if (nRec.delete(this.id)) { N.cancel(this.id); setTimeout(() => this.onend?.()); } }
};
window.jarvisHear = (id, k, text, v) => {
  const r = nRec.get(id); if (!r) return;
  if (k === 'level') Core.level(v); else if (k === 'error') r.onerror?.({ error: text }); else if (k === 'end') { nRec.delete(id); r.onend?.(); }
  else { const a = [{ transcript: text }]; a.isFinal = k === 'final'; r.onresult?.({ resultIndex: 0, results: [a] }); }
};
window.SpeechSynthesisUtterance = class { constructor(t) { this.text = t; } };
Object.defineProperty(window, 'speechSynthesis', { value: {
  getVoices: () => [], cancel() { N.hush(); nSay.clear(); },
  speak(u) { if (!N.canSpeak()) { toast('Telefonda Türkçe ses yüklü değil. Android ayarlarındaki “Metin okuma” bölümünden ekleyebilirsin.'); return setTimeout(() => u.onerror?.()); } const id = 'u' + ++nSeq; nSay.set(id, u); N.say(id, u.text); }
} });
window.jarvisSaid = (id, k) => { const u = nSay.get(id); if (!u) return; if (k === 'start') u.onstart?.(); else if (k === 'word') u.onboundary?.(); else { nSay.delete(id); u.onend?.(); } };
window.open = u => { N.browse(String(u)); return {}; };
const nSave = (name, blob) => { const f = new FileReader(); f.onload = () => { const p = N.save(name, blob.type.split(';')[0] || 'application/octet-stream', f.result.split(',')[1]); toast(p ? `Kaydedildi: ${p}` : 'Dosya kaydedilemedi.'); }; f.readAsDataURL(blob); };
const nBlob = u => { if (!u.startsWith('data:')) return fetch(u).then(r => r.blob()); const [h, b] = u.split(','); return Promise.resolve(new Blob([Uint8Array.from(atob(b), c => c.charCodeAt(0))], { type: h.slice(5).split(';')[0] })); };
const nClick = HTMLAnchorElement.prototype.click; HTMLAnchorElement.prototype.click = function () { this.download ? nBlob(this.href).then(b => nSave(this.download, b)) : nClick.call(this); };
document.addEventListener('click', e => { const a = e.target.closest?.('a[download]'); if (a) { e.preventDefault(); a.click(); } }, true);
window.jarvisCanSay = () => N.canSpeak();
