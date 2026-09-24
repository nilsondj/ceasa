package br.com.fastshop.gan.fiscalentrada.web;

import br.com.fastshop.gan.fiscalentrada.domain.MovimentoTerceiro;
import br.com.fastshop.gan.fiscalentrada.domain.SaldoTerceiro;
import br.com.fastshop.gan.fiscalentrada.domain.VesTerceiro;
import br.com.fastshop.gan.fiscalentrada.service.SaldoTerceiroService;
import br.com.fastshop.gan.fiscalentrada.web.dto.MovimentoTerceiroRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Saldo de estoque de terceiros (consignação) — equivalente a {@code ETERC}/{@code ETERCMOV}/{@code conf_terc.prg}. */
@RestController
@RequestMapping("/api/fiscal-entrada/terceiros")
public class SaldoTerceiroController {

    private final SaldoTerceiroService service;

    public SaldoTerceiroController(SaldoTerceiroService service) {
        this.service = service;
    }

    @PostMapping("/recalcular")
    public SaldoTerceiro recalcular(@NotEmpty @RequestBody List<@Valid MovimentoTerceiroRequest> movimentos) {
        List<MovimentoTerceiro> lista = movimentos.stream()
                .map(m -> new MovimentoTerceiro(m.quantidade(), m.valor(), m.ves()))
                .toList();
        return service.recalcular(lista);
    }

    @GetMapping("/inverter-ves")
    public VesTerceiro inverterVes(@RequestParam boolean documentoEhEntradaParaFastShop) {
        return service.inverterDeTfunc(documentoEhEntradaParaFastShop);
    }
}
