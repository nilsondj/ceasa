package br.com.fastshop.gan.financeiro.web;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.financeiro.domain.AlcadaCredito;
import br.com.fastshop.gan.financeiro.domain.LiberacaoCredito;
import br.com.fastshop.gan.financeiro.domain.ResultadoBaixaManual;
import br.com.fastshop.gan.financeiro.domain.StatusCredito;
import br.com.fastshop.gan.financeiro.domain.TituloReceber;
import br.com.fastshop.gan.financeiro.repository.LiberacaoCreditoRepository;
import br.com.fastshop.gan.financeiro.repository.TituloReceberRepository;
import br.com.fastshop.gan.financeiro.service.BaixaTituloService;
import br.com.fastshop.gan.financeiro.service.EstornoPixService;
import br.com.fastshop.gan.financeiro.service.LiberacaoCreditoService;
import br.com.fastshop.gan.financeiro.service.StatusCreditoService;
import br.com.fastshop.gan.financeiro.service.TransferenciaTitularidadeCreditoService;
import br.com.fastshop.gan.financeiro.web.dto.BaixaManualRequest;
import br.com.fastshop.gan.financeiro.web.dto.EstornoPixRequest;
import br.com.fastshop.gan.financeiro.web.dto.LiberacaoCreditoResponse;
import br.com.fastshop.gan.financeiro.web.dto.LiberarCreditoRequest;
import br.com.fastshop.gan.financeiro.web.dto.TituloReceberRequest;
import br.com.fastshop.gan.financeiro.web.dto.TituloReceberResponse;
import br.com.fastshop.gan.financeiro.web.dto.TransferenciaTitularidadeRequest;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Contas a receber — liberação de crédito, baixa manual, estorno PIX e transferência de
 * titularidade. Ver docs-claude/business-rules/07a-contas-receber-liberacao-credito.md.
 */
@RestController
@RequestMapping("/api/financeiro/titulos")
public class TituloReceberController {

    private final TituloReceberRepository tituloReceberRepository;
    private final LiberacaoCreditoRepository liberacaoCreditoRepository;
    private final StatusCreditoService statusCreditoService;
    private final LiberacaoCreditoService liberacaoCreditoService;
    private final BaixaTituloService baixaTituloService;
    private final EstornoPixService estornoPixService;
    private final TransferenciaTitularidadeCreditoService transferenciaService;

    public TituloReceberController(TituloReceberRepository tituloReceberRepository,
                                    LiberacaoCreditoRepository liberacaoCreditoRepository,
                                    StatusCreditoService statusCreditoService,
                                    LiberacaoCreditoService liberacaoCreditoService,
                                    BaixaTituloService baixaTituloService,
                                    EstornoPixService estornoPixService,
                                    TransferenciaTitularidadeCreditoService transferenciaService) {
        this.tituloReceberRepository = tituloReceberRepository;
        this.liberacaoCreditoRepository = liberacaoCreditoRepository;
        this.statusCreditoService = statusCreditoService;
        this.liberacaoCreditoService = liberacaoCreditoService;
        this.baixaTituloService = baixaTituloService;
        this.estornoPixService = estornoPixService;
        this.transferenciaService = transferenciaService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TituloReceberResponse criar(@Valid @RequestBody TituloReceberRequest request) {
        TituloReceber titulo = new TituloReceber();
        titulo.setEmpresa(request.empresa());
        titulo.setFilial(request.filial());
        titulo.setNumeroDocumento(request.numeroDocumento());
        titulo.setSerie(request.serie());
        titulo.setTipoDocumento(request.tipoDocumento());
        titulo.setCodigoCliente(request.codigoCliente());
        titulo.setTabela(request.tabela());
        titulo.setValor(request.valor());
        titulo.setJuros(request.juros() != null ? request.juros() : BigDecimal.ZERO);
        titulo.setDesconto(request.desconto() != null ? request.desconto() : BigDecimal.ZERO);
        titulo.setEncargoCobrado(request.encargoCobrado() != null ? request.encargoCobrado() : BigDecimal.ZERO);
        titulo.setEncargoPago(request.encargoPago() != null ? request.encargoPago() : BigDecimal.ZERO);
        titulo.setDataEmissao(request.dataEmissao());
        titulo.setDataVencimento(request.dataVencimento());
        return responder(tituloReceberRepository.save(titulo));
    }

    @GetMapping("/{id}")
    public TituloReceberResponse buscar(@PathVariable Long id) {
        return responder(buscarOuFalhar(id));
    }

    @PostMapping("/{id}/liberar")
    public LiberacaoCreditoResponse liberar(@PathVariable Long id, @Valid @RequestBody LiberarCreditoRequest request,
                                             Authentication authentication) {
        TituloReceber titulo = buscarOuFalhar(id);
        AlcadaCredito alcada = new AlcadaCredito(request.tabelasAlcada(), request.filiaisAlcada());
        String login = authentication != null ? authentication.getName() : "desconhecido";
        LiberacaoCredito liberacao = liberacaoCreditoService.liberar(
                titulo, alcada, request.filialLiberacao(), request.usuarioLiberacao(), login);
        return LiberacaoCreditoResponse.de(liberacao);
    }

    @PostMapping("/{id}/baixar")
    public TituloReceberResponse baixar(@PathVariable Long id, @Valid @RequestBody BaixaManualRequest request,
                                         Authentication authentication) {
        TituloReceber titulo = buscarOuFalhar(id);
        String usuario = authentication != null ? authentication.getName() : "desconhecido";
        ResultadoBaixaManual resultado = baixaTituloService.baixar(titulo, request.valorAplicado(),
                request.dataPagamento(), request.banco(), request.instrucao(), usuario);
        TituloReceber salvo = tituloReceberRepository.save(titulo);
        return TituloReceberResponse.de(salvo, resultado.baixaTotal() ? StatusCredito.BAIXADO
                : statusCreditoService.calcular(salvo, buscarLiberacao(salvo)));
    }

    @PostMapping("/{id}/estorno-pix")
    public TituloReceberResponse estornoPix(@PathVariable Long id, @Valid @RequestBody EstornoPixRequest request) {
        TituloReceber titulo = buscarOuFalhar(id);
        estornoPixService.aplicarEstorno(titulo, request.valorEstornado());
        return responder(tituloReceberRepository.save(titulo));
    }

    @PostMapping("/{id}/transferir")
    public TituloReceberResponse transferir(@PathVariable Long id,
                                             @Valid @RequestBody TransferenciaTitularidadeRequest request) {
        TituloReceber titulo = buscarOuFalhar(id);
        AlcadaCredito alcada = new AlcadaCredito(request.tabelasAlcada(), request.filiaisAlcada());
        transferenciaService.transferir(titulo, request.codigoClienteEsperado(), request.novoCodigoCliente(), alcada);
        return responder(tituloReceberRepository.save(titulo));
    }

    private TituloReceberResponse responder(TituloReceber titulo) {
        return TituloReceberResponse.de(titulo, statusCreditoService.calcular(titulo, buscarLiberacao(titulo)));
    }

    private Optional<LiberacaoCredito> buscarLiberacao(TituloReceber titulo) {
        return liberacaoCreditoRepository.findByEmpresaAndFilialAndNumeroDocumentoAndSerie(
                titulo.getEmpresa(), titulo.getFilial(), titulo.getNumeroDocumento(), titulo.getSerie());
    }

    private TituloReceber buscarOuFalhar(Long id) {
        return tituloReceberRepository.findById(id)
                .orElseThrow(() -> new RegraNegocioException("Titulo de contas a receber nao encontrado: " + id));
    }
}
