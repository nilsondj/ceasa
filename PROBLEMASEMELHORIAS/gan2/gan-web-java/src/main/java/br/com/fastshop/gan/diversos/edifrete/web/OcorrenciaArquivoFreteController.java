package br.com.fastshop.gan.diversos.edifrete.web;

import br.com.fastshop.gan.diversos.edifrete.service.ContagemOcorrenciaService;
import br.com.fastshop.gan.diversos.edifrete.web.dto.ContagemOcorrenciaRequest;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/diversos/edi-frete")
public class OcorrenciaArquivoFreteController {

    private final ContagemOcorrenciaService contagemOcorrenciaService;

    public OcorrenciaArquivoFreteController(ContagemOcorrenciaService contagemOcorrenciaService) {
        this.contagemOcorrenciaService = contagemOcorrenciaService;
    }

    @PostMapping("/ocorrencias/contagem")
    public Map<String, Long> contarPorNf(@Valid @RequestBody ContagemOcorrenciaRequest request) {
        return contagemOcorrenciaService.contarPorNf(request.numerosNf(), request.filiaisHabilitadas());
    }
}
