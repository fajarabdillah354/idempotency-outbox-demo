package com.codejar.payment.controller;

import com.codejar.payment.dto.DemoState;
import com.codejar.payment.messaging.OutboxRelay;
import com.codejar.payment.service.DemoService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Endpoint bantu buat ngejalanin skenario demo. Bukan bagian dari sistem pembayaran. */
@RestController
@RequestMapping("/api/demo")
public class DemoController {

    private final DemoService demoService;
    private final OutboxRelay outboxRelay;

    public DemoController(DemoService demoService, OutboxRelay outboxRelay) {
        this.demoService = demoService;
        this.outboxRelay = outboxRelay;
    }

    /** Lihat kondisi sistem: berapa charge, berapa struk, dan seterusnya. */
    @GetMapping("/state")
    public DemoState state() {
        return demoService.state();
    }

    /** Kosongkan semua data dan hitungan. */
    @PostMapping("/reset")
    public DemoState reset() {
        demoService.reset();
        return demoService.state();
    }

    /** Bikin kurir outbox "crash" tepat setelah mengirim event berikutnya. */
    @PostMapping("/relay/crash-next")
    public String crashNext() {
        outboxRelay.crashAfterNextSend();
        return "Oke. Kurir bakal crash setelah ngirim event berikutnya, sebelum sempat nandain terkirim.";
    }
}
