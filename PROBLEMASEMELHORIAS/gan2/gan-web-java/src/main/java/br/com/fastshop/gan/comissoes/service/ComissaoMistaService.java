package br.com.fastshop.gan.comissoes.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.comissoes.domain.CategoriaComissao;
import br.com.fastshop.gan.comissoes.domain.CicloApuracaoComissao;
import br.com.fastshop.gan.comissoes.domain.VigenciaComissaoMista;
import br.com.fastshop.gan.comissoes.repository.VigenciaComissaoMistaRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

/**
 * "Comissão Mista" (projeto RFS 29215, 2017) — regime substituto do cálculo padrão de comissão,
 * aplicável a vendedores de cargo específico, com percentual por categoria de item e acréscimo
 * quando o faturamento do ciclo ultrapassa um teto. Ver
 * docs-claude/business-rules/05b-comissao-regua-extrato.md, seção "Comissão Mista — regime
 * alternativo por cargo, com teto de faturamento".
 *
 * <p><b>Fora do escopo desta primeira versão</b> (ver README): a elegibilidade do vendedor
 * ({@code ComissaoMista_ValidaVendedor}/{@code _RHCARGO_COMISMISTA}) e a busca do teto de
 * faturamento por vendedor/região ({@code ComissaoMista_TabelaVendedor}/{@code COMISSAO_MISTA_TABELA}
 * + {@code COMISSAO_MISTA_VIGENCIA}) dependem do histórico de lotação do vendedor
 * ({@code RHVENDED}), não portado — quem chama resolve elegibilidade e teto externamente e passa
 * como parâmetro. Esta classe cobre apenas o cálculo determinístico: ciclo de apuração, percentual
 * por categoria e acréscimo por excedente de teto.
 */
@Service
public class ComissaoMistaService {

    private final VigenciaComissaoMistaRepository repository;

    public ComissaoMistaService(VigenciaComissaoMistaRepository repository) {
        this.repository = repository;
    }

    /**
     * Ciclo de apuração: dia 24 de um mês a dia 23 do mês seguinte — dias 1..23 pertencem ao
     * ciclo iniciado no dia 24 do mês anterior; dias 24..31 pertencem ao ciclo iniciado no
     * próprio dia 24. Equivalente a {@code CalculaPeriodoVigenciaComissao} (`lib_m1.prg:13659-13691`).
     */
    public CicloApuracaoComissao calcularCiclo(LocalDate data) {
        LocalDate inicio = data.getDayOfMonth() >= 24
                ? data.withDayOfMonth(24)
                : data.minusMonths(1).withDayOfMonth(24);
        LocalDate fim = inicio.plusMonths(1).withDayOfMonth(23);
        return new CicloApuracaoComissao(inicio, fim);
    }

    /**
     * @return o percentual vigente na data para a categoria informada
     * @throws RegraNegocioException se não houver vigência cadastrada para a data
     */
    public BigDecimal percentualPorCategoria(CategoriaComissao categoria, LocalDate data) {
        VigenciaComissaoMista vigencia = vigenciaEm(data);
        return switch (categoria) {
            case ACESSORIO -> vigencia.getPercentualAcessorio();
            case PRODUTO -> vigencia.getPercentualProduto();
            case SERVICO -> vigencia.getPercentualServico();
            case HABILITACAO -> vigencia.getPercentualHabilitacao();
        };
    }

    /**
     * Acréscimo de comissão quando o faturamento do vendedor no ciclo ultrapassa o teto
     * configurado — equivalente a {@code AcrescimoComissaoMista} (`ger_extrvend.prg:3767-4058`).
     *
     * <p><b>Nota de escopo</b>: no legado, a chamada a esta rotina está comentada/desativada na
     * função {@code main} atual (`ger_extrvend.prg:366`) — sinalizado na Fase 2 como merecendo
     * confirmação com o time de negócio se o acréscimo ainda está em vigor. Esta classe implementa
     * o cálculo para quando essa confirmação vier a favor de reativá-lo; não decide sozinha se ele
     * deve ser aplicado.
     *
     * @param faturamentoCiclo soma do faturamento elegível do vendedor no ciclo
     * @param teto             teto de faturamento do vendedor/região (de
     *                         {@code COMISSAO_MISTA_TABELA}/{@code COMISSAO_MISTA_VIGENCIA}, resolvido
     *                         externamente)
     * @param percentualExcedenteTeto percentual aplicado sobre a diferença acima do teto (coluna
     *                         {@code TETO_FAT} de {@code COMISSAO_MISTA_PERCENTUAL} vigente na data)
     * @return zero se o faturamento não ultrapassa o teto; caso contrário, o excedente multiplicado
     *         pelo percentual informado
     */
    public BigDecimal calcularAcrescimoTetoFaturamento(BigDecimal faturamentoCiclo, BigDecimal teto,
                                                         BigDecimal percentualExcedenteTeto) {
        if (faturamentoCiclo.compareTo(teto) <= 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal excedente = faturamentoCiclo.subtract(teto);
        return excedente.multiply(percentualExcedenteTeto)
                .divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
    }

    /** Conveniência que já busca o percentual do excedente de teto vigente na data, sem exigir
     *  que quem chama também tenha lido a vigência separadamente. */
    public BigDecimal calcularAcrescimoTetoFaturamento(BigDecimal faturamentoCiclo, BigDecimal teto,
                                                         LocalDate data) {
        VigenciaComissaoMista vigencia = vigenciaEm(data);
        return calcularAcrescimoTetoFaturamento(faturamentoCiclo, teto, vigencia.getPercentualExcedenteTeto());
    }

    private VigenciaComissaoMista vigenciaEm(LocalDate data) {
        List<VigenciaComissaoMista> vigentes = repository.buscarVigentesEm(data, PageRequest.of(0, 1));
        if (vigentes.isEmpty()) {
            throw new RegraNegocioException("Nao ha vigencia de Comissao Mista cadastrada para " + data);
        }
        return vigentes.get(0);
    }
}
