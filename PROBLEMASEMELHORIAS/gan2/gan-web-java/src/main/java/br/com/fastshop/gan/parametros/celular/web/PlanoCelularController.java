package br.com.fastshop.gan.parametros.celular.web;

import br.com.fastshop.gan.parametros.celular.domain.LinhaImportacaoPlano;
import br.com.fastshop.gan.parametros.celular.domain.LinhaImportacaoPreco;
import br.com.fastshop.gan.parametros.celular.service.DesativacaoPorRebateEsgotadoService;
import br.com.fastshop.gan.parametros.celular.service.ImportacaoPlanoCelularService;
import br.com.fastshop.gan.parametros.celular.service.ImportacaoPrecoCelularService;
import br.com.fastshop.gan.parametros.celular.service.VerificadorReferenciasExternasPreco;
import br.com.fastshop.gan.parametros.celular.web.dto.ImportarPlanoCelularRequest;
import br.com.fastshop.gan.parametros.celular.web.dto.ImportarPrecoCelularRequest;
import br.com.fastshop.gan.parametros.celular.web.dto.LinhaImportacaoPrecoRequest;
import jakarta.validation.Valid;
import java.util.HashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Importação de planos e preços de celular (PriceZ) — equivalente a {@code imp_celular.prg}. */
@RestController
@RequestMapping("/api/parametros/celular")
public class PlanoCelularController {

    private final ImportacaoPlanoCelularService importacaoPlanoCelularService;
    private final ImportacaoPrecoCelularService importacaoPrecoCelularService;
    private final DesativacaoPorRebateEsgotadoService desativacaoPorRebateEsgotadoService;

    public PlanoCelularController(ImportacaoPlanoCelularService importacaoPlanoCelularService,
                                   ImportacaoPrecoCelularService importacaoPrecoCelularService,
                                   DesativacaoPorRebateEsgotadoService desativacaoPorRebateEsgotadoService) {
        this.importacaoPlanoCelularService = importacaoPlanoCelularService;
        this.importacaoPrecoCelularService = importacaoPrecoCelularService;
        this.desativacaoPorRebateEsgotadoService = desativacaoPorRebateEsgotadoService;
    }

    @PostMapping("/planos/importar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void importarPlanos(@Valid @RequestBody ImportarPlanoCelularRequest request) {
        importacaoPlanoCelularService.importarArquivo(request.linhas().stream()
                .map(l -> new LinhaImportacaoPlano(l.operadora(), l.codigoPlano(), l.planoAtivo(), l.tipoPlano(),
                        l.tecel(), l.modalidade(), l.valorPlano()))
                .toList());
    }

    @PostMapping("/precos/importar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void importarPrecos(@Valid @RequestBody ImportarPrecoCelularRequest request) {
        Map<String, Boolean> tabelas = new HashMap<>();
        Map<String, Boolean> produtos = new HashMap<>();
        Map<String, Boolean> condicoesPagamento = new HashMap<>();
        for (LinhaImportacaoPrecoRequest linha : request.linhas()) {
            tabelas.put(linha.tabelaVenda(), linha.tabelaVendaExiste());
            produtos.put(linha.codigoProduto(), linha.produtoExiste());
            condicoesPagamento.put(linha.condicaoPagamento(), linha.condicaoPagamentoExiste());
        }
        VerificadorReferenciasExternasPreco verificador = new VerificadorReferenciasExternasPreco() {
            @Override
            public boolean tabelaVendaExiste(String tabela) {
                return Boolean.TRUE.equals(tabelas.get(tabela));
            }

            @Override
            public boolean produtoExiste(String codigoProduto) {
                return Boolean.TRUE.equals(produtos.get(codigoProduto));
            }

            @Override
            public boolean condicaoPagamentoExiste(String condicaoPagamento) {
                return Boolean.TRUE.equals(condicoesPagamento.get(condicaoPagamento));
            }
        };

        importacaoPrecoCelularService.importarArquivo(request.linhas().stream()
                .map(l -> new LinhaImportacaoPreco(l.tabelaVenda(), l.codigoProduto(), l.operadora(),
                        l.codigoPlano(), l.preco(), l.dataInicio(), l.dataFim(), l.valorRebate(), l.ativo(),
                        l.condicaoPagamento(), l.modalidade()))
                .toList(), verificador);
    }

    @PostMapping("/rebates/{codigoRebate}/esgotar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void esgotarRebate(@PathVariable String codigoRebate) {
        desativacaoPorRebateEsgotadoService.desativarPorCodigoRebate(codigoRebate);
    }
}
