package br.com.fastshop.gan.financeiro.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.financeiro.domain.ResultadoBaixaManual;
import br.com.fastshop.gan.financeiro.domain.TituloReceber;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.springframework.stereotype.Service;

/**
 * Baixa manual de título a partir do fluxo de caixa — equivalente a {@code cxb_cr_Baixar}
 * (`ganlib2.prg:43429-43494`). Ver
 * docs-claude/business-rules/07a-contas-receber-liberacao-credito.md, seção "Baixa manual no
 * caixa".
 *
 * <p><b>Fora de escopo desta primeira versão</b>: abatimento de {@code SCADGER->RCREDUS} e a
 * contabilização (`contab_pre`) são efeitos colaterais em outras entidades/sistemas (crédito do
 * cliente, contabilidade) — esta classe calcula e aplica só os campos do próprio
 * {@link TituloReceber}; quem chama é responsável por propagar os efeitos colaterais.
 */
@Service
public class BaixaTituloService {

    private static final BigDecimal TOLERANCIA_ARREDONDAMENTO = new BigDecimal("0.01");

    /**
     * @param valorAplicado valor sendo pago/aplicado no caixa (sempre positivo — quem chama
     *                       resolve o módulo/sinal, equivalente a {@code Abs(pv5)} no legado)
     * @throws RegraNegocioException se {@code valorAplicado} não for positivo
     */
    public ResultadoBaixaManual baixar(TituloReceber titulo, BigDecimal valorAplicado, LocalDate dataPagamento,
                                        String banco, String instrucao, String usuario) {
        if (valorAplicado == null || valorAplicado.signum() <= 0) {
            throw new RegraNegocioException("Valor aplicado na baixa deve ser positivo");
        }

        BigDecimal saldoAberto = titulo.getValor()
                .add(titulo.getJuros())
                .subtract(titulo.getDesconto())
                .subtract(titulo.getValorPago())
                .add(titulo.getEncargoCobrado())
                .subtract(titulo.getEncargoPago());

        boolean total = valorAplicado.compareTo(saldoAberto.subtract(TOLERANCIA_ARREDONDAMENTO)) >= 0;

        titulo.setDataPagamento(dataPagamento != null ? dataPagamento : LocalDate.now());
        titulo.setInstrucao(instrucao);
        titulo.setUsuarioBaixa(usuario);

        BigDecimal troco;
        if (total) {
            titulo.setValorPago(titulo.getValor().add(titulo.getJuros()).subtract(titulo.getDesconto()));
            titulo.setEncargoPago(titulo.getEncargoCobrado());
            titulo.setBaixado(true);
            titulo.setDataBaixa(titulo.getDataPagamento());
            troco = valorAplicado.subtract(saldoAberto);
        } else {
            BigDecimal encargoPendente = titulo.getEncargoCobrado().subtract(titulo.getEncargoPago()).max(BigDecimal.ZERO);
            BigDecimal paraEncargo = valorAplicado.min(encargoPendente);
            BigDecimal paraPrincipal = valorAplicado.subtract(paraEncargo);
            titulo.setEncargoPago(titulo.getEncargoPago().add(paraEncargo));
            titulo.setValorPago(titulo.getValorPago().add(paraPrincipal));
            titulo.setBaixado(false);
            troco = BigDecimal.ZERO;
        }

        return new ResultadoBaixaManual(total, troco, saldoAberto);
    }
}
