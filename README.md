# Sinov

Internetsiz işlaydigan test ilovasi (Android, Kotlin, Jetpack Compose). Reklama, akkaunt va internet ruxsati yöq.

Sahifasi va yuklab oliş: [asqotar.uz/ilova/sinov](https://asqotar.uz/ilova/sinov/)

<img src="docs/ekran-royxat.png" width="260" alt="Ekran rasmi"> <img src="docs/ekran-natija.png" width="260" alt="Ekran rasmi">

## Yuklab oliş

[Release sahifasi](https://github.com/INSHAAALLAHPROGRAMMIST/sinov/releases): hozirgi versiya **v0.1.11** (sinov versiyasi, Android 8.0+). `sinov-0.1.11.apk` faylini yuklab, telefonda oçing; Android «nomaʼlum manbadan örnatiş»ga ruxsat söraşi mumkin. Eski versiya ustiga örnatiladi, testlaringiz saqlanadi.

## Imkoniyatlar

- Savol turlari: bitta javob, bir neça javob, yozma javob (son yoki matn), tartiblaş, moslaştiriş.
- Maşq (javob darhol körinadi) va imtihon (javobni özgartiriş, ötkazib yuboriş, umumiy vaqt, ekran rasmini taqiqlaş) rejimlari.
- Mavzu va qiyinlik, mavzulardan teng miqdorda savol tanlaş, bir neça testni birlaştiriş.
- 5 ballik baho, natijalar tarixi, eng köp xato qilingan savollar.
- Test varaqasini javoblar kaliti bilan PDF qilib yuboriş.
- Boşqa ilovadan «Ulaşiş» orqali matn yoki fayl qabul qiliş.

## Savollarni kiritiş

- Word (.docx) yoki Excel (.xlsx) jadvali: 1-ustun savol, 2-ustun töğri javob, keyingilari xato variantlar. Sarlavhali jadvalga "Izoh", "Tur", "Mavzu", "Qiyinlik" ustunlarini qöşsa böladi. Tur: `bir neça`, `yozma`, `tartib`, `moslik` (javoblar bitta katakda `;` bilan; moslikda `çap | öng`).
- CSV: şu tartibda.
- Matn:

```
@ Matematika
# 2 + 2 neçaga teng?
- 3
+ 4
- 5
! oson
= izoh (majburiy emas)

# Juft sonlarni belgilang
+ 2
+ 4
- 5

# 12 ning yarmi?
> 6

# Ösiş tartibida joylang
^ 1
^ 2
^ 3

# Poytaxtlarni moslang
~ Fransiya | Parij
~ Yaponiya | Tokio
```

"1. savol / A) variant / Javob: B" körinişidagi matnni «Matn joylaş» ekranidagi tugma şu belgilarga ötkazadi.

PDF'dan olinadigan matn uçun [PDF Körgiç](https://github.com/INSHAAALLAHPROGRAMMIST/pdf-korgich)da «Ulaşiş» → «Matnni yuboriş» → Sinov.

## Çegaralar

- Savolga rasm yoki formula qöşib bölmaydi; Word va Excel'dagi rasmlar öqilmaydi.
- Test fayli parollanmaydi: uni olgan kişi töğri javoblarni ham köradi.
- Ekran rasmini taqiqlaş boşqa telefon bilan suratga olişni töxtata olmaydi.
- Natijalar faqat şu telefonda saqlanadi, öqituvçiga özi yiğilmaydi («Natijani yuboriş» matn qilib uzatadi).

## Yiğiş

Kompyuterga JDK yoki Android SDK örnatiş şart emas: GitHub Actions'dagi `build` oqimi
har push'da testlarni yurgizadi, APK esa faqat qölda işga tuşirilganda yiğiladi.

## Litsenziya

Bu loyiha **Hippocratic License 3.0** (Copyleft va Military Activities modullari) hamda muallifning qöşimça şartlari ostida beriladi: [`LICENSE`](LICENSE) (huquqiy kuçi inglizça matnda), özbekça tuşuntirma: [`LICENSE-uz.md`](LICENSE-uz.md).

Qisqaça: kod bepul va oçiq, lekin **qurol va mudofaa sanoatida, insonlar hayotiga xavf soluvçi tizimlarda, harom oziq-ovqat sanoatida hamda inson axloqi, taʼlimi va tarbiyasiga ziyon yetkazuvçi sohalarda işlatilmaydi.** Bu litsenziya işlatiş sohasini çeklagani uçun «oçiq manba» (OSI) litsenziyasi emas. Ilovadan oddiy foydalanuvçi sifatida bemalol foydalanaverasiz.
