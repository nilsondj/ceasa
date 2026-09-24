package br.com.fastshop.gan.parametros.web;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.parametros.domain.ContextoCobrancaFrete;
import br.com.fastshop.gan.parametros.domain.ItemFrete;
import br.com.fastshop.gan.parametros.domain.ResultadoCobrancaFrete;
import br.com.fastshop.gan.parametros.domain.TabelaFrete;
import br.com.fastshop.gan.parametros.domain.TipoTransporte;
import br.com.fastshop.gan.parametros.service.CalcFreteService;
import br.com.fastshop.gan.parametros.service.DeterminacaoCobrancaFreteService;
import br.com.fastshop.gan.parametros.service.DeterminacaoTipoTransporteService;
import br.com.fastshop.gan.parametros.service.TabelaFreteService;
import br.com.fastshop.gan.parametros.web.dto.CalcularFretePedidoRequest;
import br.com.fastshop.gan.parametros.web.dto.ContextoCobrancaFreteRequest;
import br.com.fastshop.gan.parametros.web.dto.DeterminarTipoTransporteRequest;
import br.com.fastshop.gan.parametros.web.dto.ItemFreteRequest;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Cálculo do frete cobrado do cliente — equivalente a {@code VrfFrete()}/{@code CalcFret()}. */
@RestController
@RequestMapping("/api/parametros/frete")
public class FreteController {

    private final TabelaFreteService tabelaFreteService;
    private final CalcFreteService calcFreteService;
    private final DeterminacaoTipoTransporteService determinacaoTipoTransporteService;
    private final DeterminacaoCobrancaFreteService determinacaoCobrancaFreteService;

    public FreteController(TabelaFreteService tabelaFreteService, CalcFreteService calcFreteService,
                            DeterminacaoTipoTransporteService determinacaoTipoTransporteService,
                            DeterminacaoCobrancaFreteService determinacaoCobrancaFreteService) {
        this.tabelaFreteService = tabelaFreteService;
        this.calcFreteService = calcFreteService;
        this.determinacaoTipoTransporteService = determinacaoTipoTransporteService;
        this.determinacaoCobrancaFreteService = determinacaoCobrancaFreteService;
    }

    @PostMapping("/tipo-transporte")
    public TipoTransporte determinarTipoTransporte(@Valid @RequestBody DeterminarTipoTransporteRequest request) {
        return determinacaoTipoTransporteService.determinar(request.transportadoraDoPedidoEhFastShop(),
                request.transportadoraDoItemPreenchida(), request.transportadoraDoItemEncontradaEmEcidentcep(),
                request.transportadoraRetiradaEncontradaEmScadger());
    }

    @PostMapping("/decisao-cobranca")
    public ResultadoCobrancaFrete decidirCobranca(@Valid @RequestBody ContextoCobrancaFreteRequest request) {
        return determinacaoCobrancaFreteService.decidir(new ContextoCobrancaFrete(
                request.codigoFrete(), request.retirada(), request.campoRetiradaPreenchido(),
                request.condicaoPagamentoBndes(), request.filialComEquipamentoFiscal()));
    }

    @PostMapping("/calcular-pedido")
    public BigDecimal calcularFretePedido(@Valid @RequestBody CalcularFretePedidoRequest request) {
        TabelaFrete tabela = tabelaFreteService.buscar(request.empresa(), request.filial(), request.tabela(),
                        request.tipoTransporte())
                .orElseThrow(() -> new RegraNegocioException("Nenhuma tabela de frete aplicavel encontrada"));
        var itens = request.itens().stream()
                .map(FreteController::toDominio)
                .toList();
        return calcFreteService.calcularFretePedido(itens, tabela);
    }

    private static ItemFrete toDominio(ItemFreteRequest request) {
        return new ItemFrete(request.quantidade(), request.valorUnitario(), request.linhaBranca(), request.isento());
    }
}
