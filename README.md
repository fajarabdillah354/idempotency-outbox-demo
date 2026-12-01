# Idempotency Key & Transactional Outbox

Studi kasus kecil soal dua masalah klasik di sistem pembayaran:

1. **Customer ke-charge dua kali** gara-gara request-nya di-retry.
2. **Pembayaran tercatat, tapi event-nya ilang** gara-gara aplikasi mati di tengah jalan.

Di sini lo bisa lihat langsung masalahnya (versi naive), terus bandingin sama versi yang udah dibenerin pakai **idempotency key** dan **transactional outbox**.

Nggak perlu install database atau Kafka. Database-nya H2 in-memory, payment gateway dan message broker-nya pura-pura (fake), jadi tinggal clone dan jalanin.

## Ceritanya

Ada endpoint buat bayar order. Alurnya:

```
Client ──> PaymentService ──> Payment Gateway (charge kartu)
                │
                ├──> Database (simpan pembayaran)
                │
                └──> Message Broker ──> ReceiptConsumer (bikin struk)
```

Kelihatannya simpel. Tapi ada dua tempat yang bisa bikin celaka.

**Masalah 1: retry.** Client ngirim request, server udah nge-charge, tapi jawabannya nggak nyampe (timeout). Client nyoba lagi. Server nge-charge lagi.

**Masalah 2: dual write.** Server nyimpen pembayaran ke database, terus mati sebelum sempet ngirim event ke broker. Pembayarannya ada, struknya nggak pernah dibuat. Nggak ada error, nggak ada jejak.

## Cara jalanin

Butuh **Java 17+** dan **Maven**.

```bash
git clone <url-repo-ini>
cd idempotency-outbox-demo
mvn spring-boot:run
```

Semua contoh request di bawah juga ada di file `demo.http` (bisa langsung diklik dari IntelliJ atau VS Code).

Buat ngecek hasil tiap skenario, pakai:

```bash
curl http://localhost:8080/api/demo/state
```

| Field | Artinya |
|-------|---------|
| `gatewayCharges` | Berapa kali kartu customer di-charge |
| `payments` | Jumlah pembayaran di database |
| `outboxPending` | Event di outbox yang belum terkirim |
| `outboxSent` | Event di outbox yang udah terkirim |
| `brokerDeliveries` | Berapa kali pesan nyampe ke broker |
| `receipts` | Jumlah struk yang dibuat |

Mau mulai dari nol lagi? `curl -X POST http://localhost:8080/api/demo/reset`

## Skenario A: request di-retry

### Versi naive

Kirim request yang sama **dua kali**:

```bash
curl -X POST http://localhost:8080/api/naive/payments \
  -H "Content-Type: application/json" \
  -d '{"orderId":"ORD-001","amount":150000}'
```

Cek state: `gatewayCharges` jadi **2**. Customer ke-charge dua kali.

### Versi aman

Kirim request yang sama **dua kali**, dengan `Idempotency-Key` yang sama:

```bash
curl -X POST http://localhost:8080/api/payments \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: 7f3a9c1e-0001" \
  -d '{"orderId":"ORD-002","amount":150000}'
```

Yang kedua balikannya `"replayed": true`, dan `gatewayCharges` cuma naik **1**.

### Cara kerjanya

Lihat `PaymentService.pay()`:

1. **Cek dulu**: key ini udah pernah dipakai? Kalau udah, balikin hasil yang lama.
2. **Pesan key-nya** dengan nyimpen pembayaran berstatus `PENDING`. Kolom `idempotency_key` punya **unique constraint**, jadi kalau ada dua request barengan, database cuma nerima satu.
3. **Charge** ke payment gateway.
4. **Tandain selesai** dan tulis event ke outbox.

Langkah 2 itu yang paling sering kelewat. "Cek dulu baru simpan" doang nggak cukup, soalnya dua request yang dateng barengan bisa sama-sama lolos pengecekan. Yang jadi wasit harus database-nya.

## Skenario B: aplikasi mati sebelum kirim event

### Versi naive

```bash
curl -X POST "http://localhost:8080/api/naive/payments?crashBeforePublish=true" \
  -H "Content-Type: application/json" \
  -d '{"orderId":"ORD-003","amount":150000}'
```

Balikannya error 500 (pura-pura crash). Cek state: `payments` nambah, tapi `receipts` **nggak nambah**, dan nggak bakal pernah nambah.

### Versi aman

Di versi aman, event **nggak dikirim langsung**. Lihat `PaymentWriter.completeWithOutbox()`:

```java
@Transactional
public Payment completeWithOutbox(Long paymentId) {
    Payment payment = paymentRepository.findById(paymentId).orElseThrow();
    payment.markCompleted();

    outboxEventRepository.save(new OutboxEvent("PaymentCompleted", json.toJson(event)));

    return payment;
}
```

Status pembayaran dan event-nya disimpan dalam **satu transaksi**. Dua-duanya kesimpen, atau dua-duanya batal.

Abis itu ada "kurir" (`OutboxRelay`) yang jalan tiap 3 detik: ngambil event yang belum terkirim, ngirim ke broker, terus nandain udah terkirim. Kalau kurirnya gagal, event-nya masih ada di tabel dan bakal dicoba lagi.

Coba bayar pakai versi aman, tunggu beberapa detik, terus cek state. `outboxSent` dan `receipts` sama-sama naik.

## Skenario C: event terkirim dua kali

Kurir bisa aja udah berhasil ngirim, terus mati sebelum sempet nandain "terkirim". Pas nyala lagi, dia ngirim ulang event yang sama.

```bash
# 1. Suruh kurir crash setelah ngirim event berikutnya
curl -X POST http://localhost:8080/api/demo/relay/crash-next

# 2. Bayar
curl -X POST http://localhost:8080/api/payments \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: 7f3a9c1e-0002" \
  -d '{"orderId":"ORD-004","amount":150000}'
```

Tunggu beberapa detik, terus cek state: `brokerDeliveries` naik **2**, tapi `receipts` cuma naik **1**.

Itu karena `ReceiptConsumer` juga idempotent. Dia nyatet ID event yang udah diproses di tabel `processed_events`, dan ngelewatin event yang ID-nya udah ada.

**Intinya:** outbox ngejamin event nggak ilang, idempotency ngejamin event nggak dobel. Dua-duanya sepaket.

## Struktur project

```
src/main/java/com/codejar/payment
├── controller/
│   ├── PaymentController.java      ← endpoint bayar (naive & aman)
│   └── DemoController.java         ← endpoint bantu buat demo
├── service/
│   ├── PaymentService.java         ← MULAI BACA DARI SINI
│   ├── PaymentWriter.java          ← semua yang @Transactional
│   ├── DemoService.java
│   ├── JsonHelper.java
│   └── SimulatedCrashException.java
├── messaging/
│   ├── OutboxRelay.java            ← kurir outbox
│   ├── OutboxScheduler.java        ← ngejalanin kurir tiap 3 detik
│   └── ReceiptConsumer.java        ← penerima event yang idempotent
├── external/
│   ├── FakePaymentGateway.java     ← gateway pura-pura
│   └── FakeMessageBroker.java      ← broker pura-pura (anggap Kafka)
├── repository/
├── entity/
│   ├── Payment.java                ← ada unique constraint di idempotency_key
│   ├── OutboxEvent.java
│   ├── ProcessedEvent.java
│   └── Receipt.java
└── dto/
```

Kalau cuma punya 5 menit, baca tiga file ini: **`PaymentService.java`**, **`PaymentWriter.java`**, dan **`ReceiptConsumer.java`**.

### Kenapa `PaymentWriter` dipisah dari `PaymentService`?

Dua alasan:

- Biar `@Transactional`-nya beneran jalan. Method yang dipanggil dari class yang sama nggak lewat proxy, jadi transaksinya nggak kebuka.
- Biar panggilan ke payment gateway terjadi **di luar** transaksi database. Kalau gateway-nya lemot, koneksi database nggak ikut ketahan.

## Test

```bash
mvn test
```

`PaymentScenarioTest.java` isinya 6 test, satu buat tiap kejadian di atas, termasuk test yang nembak 5 request barengan dengan key yang sama dan mastiin charge-nya tetep 1.

## Yang disederhanain di sini

Ini project buat belajar, jadi ada beberapa hal yang sengaja dibikin simpel:

- **Kurir outbox** cuma polling tabel tiap 3 detik. Di production, pertimbangin Spring Modulith (Event Publication Registry) atau Debezium, dan pastiin cuma satu instance kurir yang jalan.
- **Pembayaran yang nyangkut di `PENDING`** (misalnya app mati pas lagi nge-charge) belum ditangani. Di sistem beneran perlu proses rekonsiliasi ke payment gateway.
- **Idempotency key belum punya masa berlaku.** Biasanya key disimpen 24 jam sampai beberapa hari, terus dihapus.
- **Request dengan key sama tapi isi beda** belum ditolak. Idealnya dibalikin error.
- **Payment gateway beneran** biasanya nerima idempotency key juga. Terusin key lo ke sana.

## Tech stack

Java 17+, Spring Boot 3.5, Spring Data JPA, H2.

---

Dibuat oleh **Codejar** sebagai pelengkap konten edukasi di LinkedIn. Kalau ada yang bingung atau nemu yang keliru, buka issue aja.
