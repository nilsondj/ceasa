package br.com.fastshop.gan.comissoes.web;

import br.com.fastshop.gan.comissoes.service.ReguaService;
import br.com.fastshop.gan.comissoes.web.dto.ReguaGravarRequest;
import br.com.fastshop.gan.comissoes.web.dto.ReguaResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Consulta e manutenção de réguas de parâmetro — equivalente a {@code Regua()}/
 * {@code F_Grava_Valor_Regua} (`gan_regua.prg`). Ver {@code ReguaService}.
 */
@RestController
@RequestMapping("/api/comissoes/reguas")
public class ReguaController {

    private final ReguaService regua;

    public ReguaController(ReguaService regua) {
        this.regua = regua;
    }

    @GetMapping("/{chave}")
    public ReguaResponse consultar(@PathVariable String chave) {
        return new ReguaResponse(chave, regua.valores(chave), regua.concatenado(chave));
    }

    @PutMapping("/{chave}")
    public ReguaResponse gravar(@PathVariable String chave, @Valid @RequestBody ReguaGravarRequest request) {
        regua.gravar(chave, request.valores());
        return new ReguaResponse(chave, regua.valores(chave), regua.concatenado(chave));
    }
}
