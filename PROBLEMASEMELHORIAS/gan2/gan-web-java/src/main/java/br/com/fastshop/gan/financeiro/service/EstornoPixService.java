package br.com.fastshop.gan.financeiro.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.financeiro.domain.TituloReceber;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.springframework.stereotype.Service;

/**
 * Baixa automática parcial-acumulativa de crédito de devolução por estorno de PIX — equivalente a
 * {@code baixaDevEstornoPix} (`ganlib6.prg:20870-20927`, projeto "Estorno Automático via PIX",
 * DMND0002137). Ver docs-claude/business-rules/07a-contas-receber-liberacao-credito.md, seção
 * "Baixa automática de estorno via PIX".
 *
 * <p><b>Correção preservada do achado da Fase 2</b>: {@code RUSERBX := "FINANC."} é o mesmo valor
 * sentinela usado em outro contexto para "bloqueado financeiro" (ver
 * docs-claude/business-rules/01a-cliente-fornecedor-credito.md) — aqui significa apenas "baixado
 * automaticamente pelo processo financeiro de estorno PIX". Mantido idêntico ao legado por ora;
 * ver decisão de design no README sobre separar esses dois significados em campos distintos.
 */
@Service
public class EstornoPixService {

    private static final String USUARIO_BAIXA_ESTORNO = "FINANC.";
    private static final String INSTRUCAO_ESTORNO = "Estorno Automatico";

    /**
     * @param titulo         título de devolução ({@code valor < 0})
     * @param valorEstornado valor do estorno PIX, sempre positivo
     * @return {@code true} se o estorno quitou o crédito por completo (baixa total)
     * @throws RegraNegocioException se o título não for um crédito de devolução ou o valor
     *         estornado não for positivo
     */
    public boolean aplicarEstorno(TituloReceber titulo, BigDecimal valorEstornado) {
        if (titulo.getValor().signum() >= 0) {
            throw new RegraNegocioException("Estorno PIX so se aplica a credito de devolucao (valor < 0)");
        }
        if (valorEstornado == null || valorEstornado.signum() <= 0) {
            throw new RegraNegocioException("Valor estornado deve ser positivo");
        }

        BigDecimal novoValorPago = titulo.getValorPago().subtract(valorEstornado);
        titulo.setValorPago(novoValorPago);
        titulo.setInstrucao(INSTRUCAO_ESTORNO);

        boolean baixaTotal = novoValorPago.compareTo(titulo.getValor()) <= 0;
        if (baixaTotal) {
            titulo.setBaixado(true);
            titulo.setDataBaixa(LocalDate.now());
            titulo.setUsuarioBaixa(USUARIO_BAIXA_ESTORNO);
        } else {
            titulo.setDataPagamento(titulo.getDataEmissao());
        }
        return baixaTotal;
    }
}
