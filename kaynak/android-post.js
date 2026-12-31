/* ---------- Telefona özel araçlar ---------- */
delete PC_TOOLS.bilgisayar; delete PC_TOOLS.uygulama_ac;
Object.assign(PC_TOOLS, {
  uygulama_ac: ['Uygulamayı açıyor', 'Telefonda yüklü bir uygulamayı açar.', O({ uygulama: str('Uygulamanın adı, ör. WhatsApp') }), async a => pc('open', { app: a.uygulama })],
  telefon: ['Telefona komut veriyor', 'Ses düzeyini, müziği ve feneri yönetir.', O({ komut: { type: 'string', enum: ['ses_ac', 'ses_kis', 'sessiz', 'oynat_duraklat', 'sonraki', 'onceki', 'fener_ac', 'fener_kapat'] } }), async a => pc('control', { cmd: a.komut })],
  alarm_kur: ['Alarm kuruyor', 'Telefonun Saat uygulamasında önümüzdeki 24 saat içinde çalacak bir alarm kurar.', O({ saat: num('0-23'), dakika: num('0-59'), ad: str('Alarm adı') }), async a => pc('clock', a)],
  numara_cevir: ['Numarayı hazırlıyor', 'Telefon çeviricisini numarayla açar. Aramayı kullanıcı başlatır.', O({ numara: str('Telefon numarası') }), async a => pc('dial', a)],
  mesaj_hazirla: ['Mesajı hazırlıyor', 'SMS taslağı açar. Göndermeyi kullanıcı yapar.', O({ metin: str('Mesaj metni'), numara: str('Telefon numarası, biliniyorsa') }, ['metin']), async a => pc('message', a)],
  haritada_ac: ['Haritayı açıyor', 'Bir yeri harita uygulamasında gösterir.', O({ yer: str('Yer adı veya adres') }), async a => pc('navigate', a)]
});
TOOLS.bak[1] = 'Kameradan tek kare görüntü alır ve inceler. Telefon ekranını göremez.'; TOOLS.bak[2] = O({ kaynak: { type: 'string', enum: ['kamera'] } });
IDEAS[4] = 'Kameraya bak ve ne gördüğünü anlat'; $('#scrBtn').hidden = $('#fullBtn').hidden = true; $('#pc h2').textContent = 'Telefon';
window.jarvisBack = () => { const d = document.querySelector('dialog[open]'); if (d) { d.close(); return true; } if ($('#rail').classList.contains('open')) { $('#rail').classList.remove('open'); return true; } if (state !== 'idle') { stopAll(); return true; } return false; };
window.jarvisAssist = () => { if (KEY) { stopAll(); hear.command(); } };
