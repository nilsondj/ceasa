package br.com.fastshop.gan.parametros.web;

import br.com.fastshop.gan.parametros.domain.TipoDocumentoId;
import br.com.fastshop.gan.parametros.service.ConsultaIdService;
import br.com.fastshop.gan.parametros.service.GeradorIdService;
import br.com.fastshop.gan.parametros.service.RotacaoSerieService;
import br.com.fastshop.gan.parametros.web.dto.GerarIdRequest;
import br.com.fastshop.gan.parametros.web.dto.SerieRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Gerador/consulta de identificadores de documento — equivalente a {@code PegaId()}/
 * {@code ConsultaId()}. Ver {@code GeradorIdService}/{@code ConsultaIdService}.
 */
@RestController
@RequestMapping("/api/parametros/ids")
public class GeradorIdController {

    private final GeradorIdService geradorIdService;
    private final ConsultaIdService consultaIdService;
    private final RotacaoSerieService rotacaoSerieService;

    public GeradorIdController(GeradorIdService geradorIdService, ConsultaIdService consultaIdService,
                                RotacaoSerieService rotacaoSerieService) {
        this.geradorIdService = geradorIdService;
        this.consultaIdService = consultaIdService;
        this.rotacaoSerieService = rotacaoSerieService;
    }

    @GetMapping("/{tipo}")
    public long consultar(@PathVariable TipoDocumentoId tipo, @RequestParam Integer empresa,
                           @RequestParam String filial) {
        return consultaIdService.consultarUltimoId(tipo, empresa, filial);
    }

    @PostMapping("/{tipo}/gerar")
    public long gerar(@PathVariable TipoDocumentoId tipo, @Valid @RequestBody GerarIdRequest request) {
        return geradorIdService.gerarProximoId(tipo, request.empresa(), request.filial());
    }

    @PostMapping("/series/proxima")
    public String proximaSerie(@Valid @RequestBody SerieRequest request) {
        return rotacaoSerieService.proximaSerie(request.serieAtual());
    }
}
