# GeoWatch History — Xiaomi Watch S4 (HyperOS / Vela QuickApp)

ეს არის **Xiaomi Watch S4**-ისთვის განკუთვნილი პატარა **QuickApp (`.rpk`)** აპლიკაცია, რომელიც იღებს **GeoWatchBridge**-ის მიერ ქართულიდან ლათინურად ტრანსლიტერირებულ შეტყობინებებს და ინახავს მათ საათის მეხსიერებაში (ბოლო **100** შეტყობინება).

## ფუნქციები
- `system.interconnect` — იღებს შეტყობინებებს ტელეფონის აპიდან JSON პროტოკოლით (`notif`, `batch`, `clear`).
- `system.storage` — ინახავს შეტყობინებების ისტორიას საათზე გადატვირთვის შემდეგაც.
- `system.vibrator` — მოკლე ვიბრაცია ახალი მესიჯის მოსვლისას.
- AMOLED შავი, მრგვალი ეკრანისთვის ოპტიმიზირებული UI (**466×466 px**).
- დეტალური ხედი, ცალკეული მესიჯის წაშლა და მთლიანი ისტორიის გასუფთავება.

## `.rpk` პაკეტის აწყობა
1. დაამატე აპის აიკონი: `watch-app/src/common/logo.png` (მაგ. `192×192` PNG).
2. გახსენი პროექტი **Xiaomi Vela QuickApp Studio** (`AIoT IDE`) ან ტერმინალში გაუშვი:
   ```bash
   cd watch-app
   npm install
   npm run build
   ```
3. აწყობილი `.rpk` ფაილი შეიქმნება `watch-app/dist/` საქაღალდეში.

## საათზე დაინსტალირება (Xiaomi Watch S4)
- **ვარიანტი 1 (Notify for Xiaomi):** აპში გადადი საათის აპლიკაციების მენეჯერში (`Watch Apps`) და აირჩიე აწყობილი `.rpk` ფაილი.
- **ვარიანტი 2 (AIoT IDE / Mi Fitness Developer):** დააკავშირე საათი USB/Bluetooth დებაგით და გაუშვი პირდაპირი ინსტალაცია.

## ტელეფონის აპთან (`GeoWatchBridge`) დაკავშირება
საათისა და ტელეფონის პირდაპირი `interconnect` კომუნიკაციისთვის საჭიროა:
1. აპის დარეგისტრირება **Xiaomi IoT / Wearable Developer Portal**-ზე.
2. ოფიციალური **Xiaomi Wearable SDK (`com.xiaomi.xms.wearable`)** `.aar` ფაილის ჩამატება `app/libs/`-ში (რადგან Maven Central-ზე საჯაროდ არ დევს).
3. `WatchSyncProtocol.kt`-ით დაგენერირებული JSON-ის გაგზავნა `MessageApi.sendMessage(...)`-ით საათის პაკეტის სახელზე: `com.example.geowatchbridge.watch`.

## JSON პროტოკოლი
- ერთი შეტყობინება:
  ```json
  {
    "type": "notif",
    "item": {
      "id": "uuid",
      "app": "WhatsApp",
      "title": "Giorgi",
      "text": "gamarjoba! rogor khar?",
      "ts": 1735550000000
    }
  }
  ```
- სრული ისტორიის სინქრონიზაცია:
  ```json
  {
    "type": "batch",
    "items": [ ... ]
  }
  ```
- საათზე ისტორიის გასუფთავება:
  ```json
  {
    "type": "clear"
  }
  ```
