package br.com.fastshop.gan.fiscalentrada.web;

import br.com.fastshop.gan.fiscalentrada.domain.ContextoContabilizacaoNfse;
import br.com.fastshop.gan.fiscalentrada.domain.ContextoImportacaoRps;
import br.com.fastshop.gan.fiscalentrada.domain.ResultadoContabilizacaoNfse;
import br.com.fastshop.gan.fiscalentrada.domain.ResultadoImportacaoRps;
import br.com.fastshop.gan.fiscalentrada.service.ImportacaoRpsService;
import br.com.fastshop.gan.fiscalentrada.service.NfseContabilizacaoService;
import br.com.fastshop.gan.fiscalentrada.web.dto.ContextoContabilizacaoNfseRequest;
import br.com.fastshop.gan.fiscalentrada.web.dto.ContextoImportacaoRpsRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Importação de retorno de RPS/NFS-e da prefeitura — equivalente a {@code NFEImporta*()}/{@code NFEContabiliza()}. */
@RestController
@RequestMapping("/api/fiscal-entrada/rps")
public class ImportacaoRpsController {

    private final ImportacaoRpsService importacaoRpsService;
    private final NfseContabilizacaoService nfseContabilizacaoService;

    public ImportacaoRpsController(ImportacaoRpsService importacaoRpsService,
                                    NfseContabilizacaoService nfseContabilizacaoService) {
        this.importacaoRpsService = importacaoRpsService;
        this.nfseContabilizacaoService = nfseContabilizacaoService;
    }

    @PostMapping("/processar-linha")
    public ResultadoImportacaoRps processarLinha(@Valid @RequestBody ContextoImportacaoRpsRequest request) {
        return importacaoRpsService.processarLinha(new ContextoImportacaoRps(
                request.inscricaoMunicipalPrestadorEncontrada(), request.rpsEncontrado(), request.situacaoNota(),
                request.numeroNfse(), request.dataNfse(), request.notaJaCanceladaAntes()));
    }

    @PostMapping("/contabilizar")
    public ResultadoContabilizacaoNfse contabilizar(@Valid @RequestBody ContextoContabilizacaoNfseRequest request) {
        return nfseContabilizacaoService.avaliar(new ContextoContabilizacaoNfse(
                request.flagContabilizado(), request.numeroNfse(), request.numeroNfseCancelamento(),
                request.statusAtual(), request.cartaoPosa()));
    }
}
