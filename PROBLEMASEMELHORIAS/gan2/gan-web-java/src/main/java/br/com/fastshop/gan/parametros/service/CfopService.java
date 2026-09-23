package br.com.fastshop.gan.parametros.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.parametros.domain.ContextoRetornaCfop;
import br.com.fastshop.gan.parametros.domain.ResultadoCfop;
import br.com.fastshop.gan.parametros.domain.SufixoCfop;
import br.com.fastshop.gan.parametros.repository.SufixoCfopRepository;
import org.springframework.stereotype.Service;

/**
 * Determinação de CFOP por tipo de movimento interno — equivalente a {@code Retorna_CfOP()}
 * (`ganlib4.prg:38224-38473`). Ver
 * docs-claude/business-rules/08d-natureza-operacao-calendario.md, seção "Determinação do CFOP/NOP
 * de uma operação".
 *
 * <p><b>Correção deliberada e simplificação de design (achado 🔴 da Fase 2)</b>: o legado é uma
 * tabela de decisão fixa de 66 blocos {@code case} no código-fonte, com um bug funcional real
 * confirmado ({@code [C3]}): o tipo {@code "R2"} (devolução de venda) caía sempre no primeiro de
 * dois blocos {@code case} que o continham, ignorando substituição tributária mesmo quando
 * deveria considerá-la — o próprio autor do sistema escreveu uma versão corrigida
 * ({@code Retorna_CfOP_New()}) que **nunca chegou a ser chamada** em produção. Em vez de portar os
 * 66 blocos como código Java (replicando o risco de duplicidade que causou o bug), esta reescrita
 * usa uma <b>tabela de decisão configurável</b> ({@link SufixoCfop}, chave única
 * {@code tipoMovimento + comSubstituicaoTributaria}) — a mesma duplicidade que gerou o bug
 * {@code [C3]} é estruturalmente impossível aqui, e o restante do mapeamento tipo→sufixo (que no
 * legado já é parcialmente feito via régua {@code _RNOP}) fica todo em configuração, não em
 * código. A lista completa de ~30 tipos de movimento e seus sufixos precisa ser migrada dos dados
 * reais de produção antes de ir para produção — não portada aqui (ver README).
 */
@Service
public class CfopService {

    private final SufixoCfopRepository sufixoCfopRepository;

    public CfopService(SufixoCfopRepository sufixoCfopRepository) {
        this.sufixoCfopRepository = sufixoCfopRepository;
    }

    /**
     * @throws RegraNegocioException se {@code ctx.fba()} for {@code true} sem
     *         {@code ctx.cfopOrigem()} informado, ou se não houver sufixo cadastrado para o tipo
     *         de movimento e a combinação de substituição tributária informados
     */
    public ResultadoCfop determinar(ContextoRetornaCfop ctx) {
        String primeiroDigito = primeiroDigito(ctx);

        if (ctx.fba()) {
            if (ctx.cfopOrigem() == null || ctx.cfopOrigem().length() != 4) {
                throw new RegraNegocioException("CFOP de origem invalido para movimento FBA");
            }
            String sufixoOrigem = ctx.cfopOrigem().substring(1);
            return new ResultadoCfop(primeiroDigito + sufixoOrigem, "FBA_REAPROVEITA_ORIGEM");
        }

        SufixoCfop sufixo = sufixoCfopRepository
                .findByTipoMovimentoAndComSubstituicaoTributaria(ctx.tipoMovimento(), ctx.comSubstituicaoTributaria())
                .orElseThrow(() -> new RegraNegocioException(
                        "Nao ha sufixo de CFOP cadastrado para o tipo de movimento " + ctx.tipoMovimento()
                                + " (substituicao tributaria=" + ctx.comSubstituicaoTributaria() + ")"));

        return new ResultadoCfop(primeiroDigito + sufixo.getSufixo(), "TABELA_" + ctx.tipoMovimento());
    }

    /** {@code cIniCFOP}: 1/2 para entrada (mesmo estado/interestadual), 5/6 para saída. */
    private String primeiroDigito(ContextoRetornaCfop ctx) {
        boolean mesmoEstado = ctx.ufOrigem() != null && ctx.ufOrigem().equals(ctx.ufDestino());
        if (ctx.movimentoDeEntrada()) {
            return mesmoEstado ? "1" : "2";
        }
        return mesmoEstado ? "5" : "6";
    }
}
