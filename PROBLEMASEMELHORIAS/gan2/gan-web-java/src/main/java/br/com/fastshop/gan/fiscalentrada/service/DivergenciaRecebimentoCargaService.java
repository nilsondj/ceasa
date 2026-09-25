package br.com.fastshop.gan.fiscalentrada.service;

import br.com.fastshop.gan.fiscalentrada.domain.ItemDivergenciaCarga;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Tolerância/divergência entre esperado e recebido na conferência de carga — não existe percentual
 * configurável, é um mecanismo de dois pontos: a quantidade recebida nunca pode exceder a faturada
 * (`gan_2.prg:9522`), e quando **todos** os itens da NF não têm nada efetivamente recebido, é uma
 * devolução total (`gan_2.prg:10376-10511`). Ver
 * docs-claude/business-rules/09d-carga-doca-contabilizacao-sap.md, seção 1.5.
 */
@Service
public class DivergenciaRecebimentoCargaService {

    public boolean quantidadeRecebidaValida(BigDecimal quantidadeFaturada, BigDecimal quantidadeRecebida) {
        return quantidadeRecebida.compareTo(quantidadeFaturada) <= 0;
    }

    /** {@code qtdedev := qtdefat - qtdeent}. */
    public BigDecimal calcularQuantidadeDivergente(BigDecimal quantidadeFaturada, BigDecimal quantidadeRecebida) {
        return quantidadeFaturada.subtract(quantidadeRecebida);
    }

    /**
     * {@code qtdedev+qtdedev_av == qtdefat} para **todos** os itens — nada foi efetivamente
     * recebido, a rotina não gera remito e instrui o uso da própria NF do fornecedor como
     * comprovante de devolução.
     */
    public boolean notaDevolvidaTotalmente(List<ItemDivergenciaCarga> itens) {
        return itens.stream().allMatch(item -> item.quantidadeDevolvida().add(item.quantidadeDevolvidaAvaria())
                .compareTo(item.quantidadeFaturada()) == 0);
    }

    /** {@code lDevTotal := at(ffir, regua("_WMSSAPFIL")) == 0} — atalho só roda fora do WMS. */
    public boolean atalhoDevolucaoTotalAplicavel(boolean filialUsaWms) {
        return !filialUsaWms;
    }
}
