package br.com.fastshop.gan.fiscalentrada.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.fiscalentrada.domain.ControleIcmsSt;
import br.com.fastshop.gan.fiscalentrada.repository.ControleIcmsStRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Controle de recolhimento de ICMS-ST — equivalente ao fluxo de confirmação de {@code relst.prg}
 * (seção 1.1). Ver docs-claude/business-rules/10b-controle-st-nfse-piscofins-consignacao.md.
 *
 * <p><b>Fora de escopo desta primeira versão</b>: o levantamento de pendências (varredura de
 * {@code ERENT}/{@code ERECOMP} comparando contra a ausência de registro pago, seção 1.2) depende
 * de entidades fiscais de entrada não modeladas nesta reescrita — esta classe cobre apenas o
 * ciclo de vida do registro de controle a partir da confirmação de recolhimento em diante. A
 * geração de arquivo bancário Bradesco (OBB/GARE) também não é portada — apenas o flag
 * {@link ControleIcmsSt#isGareGerada()} que sinaliza que ela ocorreu.
 */
@Service
public class ControleIcmsStService {

    private static final DateTimeFormatter FORMATO_HORA = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final ControleIcmsStRepository repository;

    public ControleIcmsStService(ControleIcmsStRepository repository) {
        this.repository = repository;
    }

    /**
     * Confirma o recolhimento do ICMS-ST para uma NF+produto — cria o registro se não existir
     * (equivalente a {@code relst.prg:2367-2370}: só cria se o item está sendo marcado como
     * pago) ou atualiza o existente, desde que ainda não tenha sido contabilizado.
     *
     * @throws RegraNegocioException se o registro já estiver contabilizado ({@code FLAGCTB}) —
     *         nesse caso está travado contra reescrita pela tela de confirmação, igual ao legado
     */
    @Transactional
    public ControleIcmsSt confirmarRecolhimento(String cnpjFornecedor, String numeroNotaFiscal,
                                                 LocalDate dataEmissaoNota, String codigoProduto,
                                                 BigDecimal valorSt, LocalDate dataPagamento, String usuario) {
        ControleIcmsSt controle = repository
                .findByCnpjFornecedorAndNumeroNotaFiscalAndDataEmissaoNotaAndCodigoProduto(
                        cnpjFornecedor, numeroNotaFiscal, dataEmissaoNota, codigoProduto)
                .orElseGet(() -> novoControle(cnpjFornecedor, numeroNotaFiscal, dataEmissaoNota, codigoProduto));

        if (controle.isContabilizado()) {
            throw new RegraNegocioException("Registro ja contabilizado, nao pode ser alterado");
        }

        controle.setValorSt(valorSt);
        controle.setPago(true);
        controle.setDataPagamento(dataPagamento != null ? dataPagamento : LocalDate.now());
        controle.setObservacaoPagamento(formatarObservacao(usuario));
        return repository.save(controle);
    }

    /**
     * Marca o registro como paga via importação em lote — equivalente a {@code importa_dados()}
     * (`relst.prg:6195`).
     *
     * <p><b>Risco preservado do legado, não corrigido aqui</b>: não há validação de valor nem de
     * número de guia GARE contra o {@code valorSt} já calculado — o método confia inteiramente no
     * chamador (o arquivo importado, no legado). Ver decisão de design no README antes de expor
     * este método a uma importação em massa sem conferência item a item.
     *
     * @throws RegraNegocioException se o registro não existir (equivalente a "NF nao localizada"
     *         no log de importação do legado) ou já estiver contabilizado
     */
    @Transactional
    public ControleIcmsSt importarComoPago(String cnpjFornecedor, String numeroNotaFiscal,
                                            LocalDate dataEmissaoNota, String codigoProduto, String usuario) {
        ControleIcmsSt controle = repository
                .findByCnpjFornecedorAndNumeroNotaFiscalAndDataEmissaoNotaAndCodigoProduto(
                        cnpjFornecedor, numeroNotaFiscal, dataEmissaoNota, codigoProduto)
                .orElseThrow(() -> new RegraNegocioException("NF nao localizada em STCONTROLE"));

        if (controle.isContabilizado()) {
            throw new RegraNegocioException("Registro ja contabilizado, nao pode ser alterado");
        }

        controle.setPago(true);
        controle.setDataPagamento(LocalDate.now());
        controle.setObservacaoPagamento(formatarObservacao(usuario));
        return repository.save(controle);
    }

    /** @throws RegraNegocioException se o registro ainda não estiver pago */
    public void gerarGare(ControleIcmsSt controle) {
        if (!controle.isPago()) {
            throw new RegraNegocioException("Nao e possivel gerar GARE para item nao pago");
        }
        controle.setGareGerada(true);
    }

    /**
     * Equivalente a {@code Gera_SAP()} (`relst.prg:7013-7077`) — único ponto que grava
     * {@code FLAGCTB="1"} no legado.
     *
     * @throws RegraNegocioException se o registro não estiver pago, ou já estiver contabilizado
     */
    public void contabilizar(ControleIcmsSt controle) {
        if (!controle.isPago()) {
            throw new RegraNegocioException("Nao e possivel contabilizar item nao pago");
        }
        if (controle.isContabilizado()) {
            throw new RegraNegocioException("Registro ja contabilizado");
        }
        controle.setContabilizado(true);
    }

    private ControleIcmsSt novoControle(String cnpjFornecedor, String numeroNotaFiscal,
                                         LocalDate dataEmissaoNota, String codigoProduto) {
        ControleIcmsSt controle = new ControleIcmsSt();
        controle.setCnpjFornecedor(cnpjFornecedor);
        controle.setNumeroNotaFiscal(numeroNotaFiscal);
        controle.setDataEmissaoNota(dataEmissaoNota);
        controle.setCodigoProduto(codigoProduto);
        return controle;
    }

    private String formatarObservacao(String usuario) {
        return usuario + " " + LocalTime.now().format(FORMATO_HORA);
    }
}
