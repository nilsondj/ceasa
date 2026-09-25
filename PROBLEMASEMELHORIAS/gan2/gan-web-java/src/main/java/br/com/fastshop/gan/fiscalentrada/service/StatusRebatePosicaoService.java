package br.com.fastshop.gan.fiscalentrada.service;

import br.com.fastshop.gan.fiscalentrada.domain.StatusRebatePosicao;
import java.time.LocalDate;
import org.springframework.stereotype.Service;

/**
 * Equivalente a {@code ret_stsreb()} (`ganlib2.prg:32362-32409`) — o status de uma posição de
 * {@code ECREBPOS} não é um campo persistido, é calculado a cada consulta, nesta ordem exata de
 * prioridade (primeira condição verdadeira decide). Ver
 * docs-claude/business-rules/09b-custo-reposicao-rebate.md, seção 5.1.
 *
 * <p><b>🟡 Achado de UX não corrigido, replicado como está</b>: a checagem de "ND Emitida" ocorre
 * **antes** da checagem de "Cancelado" — uma posição que teve Nota de Débito emitida e depois foi
 * cancelada continua aparecendo como {@code ND_EMITIDA}, nunca {@code CANCELADO}, em qualquer
 * consulta. A Fase 2 marca isso como ponto de validação humana (possível bug de exibição, não
 * confirmado como intencional) — replicado literalmente, não corrigido.
 *
 * <p><b>Observação estrutural desta reescrita</b>: as condições de {@code ABERTO} e
 * {@code FINALIZADO} são complementares por De Morgan (uma é exatamente a negação lógica da
 * outra) — logo, quando nem ND nem cancelamento estão presentes, o resultado é sempre um dos
 * dois, nunca {@code RETROATIVO}/{@code INDEFINIDO} na ordem de prioridade tal como documentada.
 * Replicado exatamente como está (o comportamento em produção pode divergir se `ECODRETR`
 * influenciar `edtfim`/`equant`/`equant_us` de forma não capturada nesta leitura).
 */
@Service
public class StatusRebatePosicaoService {

    public StatusRebatePosicao calcular(LocalDate dataFim, LocalDate hoje, int quantidadeLimite,
                                         int quantidadeUsada, boolean interrompida, boolean notaDebitoEmitida,
                                         boolean cancelada, boolean retroativa) {
        boolean semLimiteOuComSaldo = quantidadeLimite == 0 || quantidadeUsada < quantidadeLimite;
        if (!dataFim.isBefore(hoje) && semLimiteOuComSaldo && !interrompida) {
            return StatusRebatePosicao.ABERTO;
        }
        if (notaDebitoEmitida) {
            return StatusRebatePosicao.ND_EMITIDA;
        }
        if (cancelada) {
            return StatusRebatePosicao.CANCELADO;
        }
        boolean limiteEstourado = quantidadeLimite != 0 && quantidadeUsada >= quantidadeLimite;
        if (dataFim.isBefore(hoje) || limiteEstourado || interrompida) {
            return StatusRebatePosicao.FINALIZADO;
        }
        if (retroativa) {
            return StatusRebatePosicao.RETROATIVO;
        }
        return StatusRebatePosicao.INDEFINIDO;
    }
}
