package br.com.fastshop.gan.comissoes.service;

import br.com.fastshop.gan.comissoes.domain.ResultadoComissaoCruzadaAutomacao;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Os três percentuais fixos de comissão cruzada do canal Fast Life Arquitetos — extraídos para
 * configuração explícita em vez de ficarem hardcoded sem régua no código-fonte. Ver
 * docs-claude/business-rules/05b-comissao-regua-extrato.md, "Comissão cruzada Fast Life
 * (indicação entre canais)".
 *
 * <p><b>Fora de escopo</b>: a busca do registro de repasse (`FFL_COMIS`, chave empresa+filial+
 * pedido+tabela) e a localização do coordenador/representante vigente (`FFL_COORD`/
 * {@code REPRCOM}) — cadastros/vigências fora do escopo desta leitura, resolvidos pelo chamador.
 * Este serviço só aplica os percentuais, não decide se se aplicam.
 *
 * <p><b>Achado herdado, não resolvido aqui</b>: a Fase 2 recomenda confirmar com o negócio se o
 * canal Fast Life Arquitetos ainda está em uso ativo antes de investir mais nesta área — os
 * percentuais aqui são só a extração para configuração, não uma decisão sobre vigência.
 */
@Service
public class ComissaoCruzadaFastLifeService {

    private static final BigDecimal CEM = new BigDecimal("100");

    private final BigDecimal percentualOrigemAutomacaoCruzada;
    private final BigDecimal percentualDestinoAutomacaoCruzada;
    private final BigDecimal percentualCoordenador;
    private final BigDecimal percentualRepresentante;

    public ComissaoCruzadaFastLifeService(
            @Value("${gan.comissoes.fastlife.automacao-cruzada.origem:1.1}") BigDecimal percentualOrigemAutomacaoCruzada,
            @Value("${gan.comissoes.fastlife.automacao-cruzada.destino:0.4}") BigDecimal percentualDestinoAutomacaoCruzada,
            @Value("${gan.comissoes.fastlife.coordenador:0.2}") BigDecimal percentualCoordenador,
            @Value("${gan.comissoes.fastlife.representante:0.3}") BigDecimal percentualRepresentante) {
        this.percentualOrigemAutomacaoCruzada = percentualOrigemAutomacaoCruzada;
        this.percentualDestinoAutomacaoCruzada = percentualDestinoAutomacaoCruzada;
        this.percentualCoordenador = percentualCoordenador;
        this.percentualRepresentante = percentualRepresentante;
    }

    /** {@code nComis_De := nValorProd * 0.011}, {@code nComis_Pa := nValorProd * 0.004}. */
    public ResultadoComissaoCruzadaAutomacao calcularAutomacaoCruzada(BigDecimal valorProdutoOuServico) {
        return new ResultadoComissaoCruzadaAutomacao(
                aplicarPercentual(valorProdutoOuServico, percentualOrigemAutomacaoCruzada),
                aplicarPercentual(valorProdutoOuServico, percentualDestinoAutomacaoCruzada));
    }

    /**
     * {@code Coord_FastLife()} — 0,2% quando a linha vendida é "AR" (automação) na tabela "FL".
     */
    public BigDecimal calcularCoordenador(BigDecimal valorProdutoOuServico, boolean linhaAutomacaoNaTabelaFl) {
        if (!linhaAutomacaoNaTabelaFl) {
            return BigDecimal.ZERO;
        }
        return aplicarPercentual(valorProdutoOuServico, percentualCoordenador);
    }

    /**
     * {@code f_ReprCom_FastLife()} — 0,3% fixo, apenas para tabelas "F7" ou "FL".
     */
    public BigDecimal calcularRepresentante(BigDecimal valorItem, boolean tabelaF7OuFl) {
        if (!tabelaF7OuFl) {
            return BigDecimal.ZERO;
        }
        return aplicarPercentual(valorItem, percentualRepresentante);
    }

    private BigDecimal aplicarPercentual(BigDecimal valor, BigDecimal percentual) {
        return valor.multiply(percentual).divide(CEM, 2, RoundingMode.HALF_UP);
    }
}
