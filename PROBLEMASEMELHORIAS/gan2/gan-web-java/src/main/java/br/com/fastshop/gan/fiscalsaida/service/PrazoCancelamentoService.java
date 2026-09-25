package br.com.fastshop.gan.fiscalsaida.service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Prazo legal de cancelamento de NF-e — equivalente ao bloco de `Consiste_Canc_Saida`
 * (`ganlib3.prg:16529-16548`, idêntico para entrada em `:16746-16763`). Ver
 * docs-claude/business-rules/02c-sefaz-cancelamento-monitoramento.md, seção "Prazo legal de
 * cancelamento (achado crítico de compliance)".
 *
 * <p><b>🔴 Achado de compliance não resolvido nesta versão</b> — a Fase 2 marca este ponto como
 * exigindo validação humana/fiscal/jurídica antes de virar código de produção:
 * <ul>
 *   <li>O prazo padrão ({@code _PRAZONFECANCELA}) e as exceções por UF
 *       ({@code _PRAZONFECANCELAEXCE}) são parâmetros de sistema (réguas), não constantes — devem
 *       ser lidos do banco de produção, nunca assumidos como "24h" fixas. Recebidos aqui já
 *       resolvidos pelo chamador; o formato exato da string de exceções por UF não foi documentado
 *       pela Fase 2 ("ponto de risco de parsing incorreto"), por isso não é parseado aqui — o mapa
 *       já vem pronto.</li>
 *   <li>A lista de usuários que podem cancelar **fora do prazo legal**
 *       ({@code _PODECANLNFEHRS}) é um bypass administrativo com implicação fiscal/legal direta —
 *       a Fase 2 recomenda validação explícita com a área fiscal/jurídica sobre a legalidade e o
 *       registro de auditoria desses cancelamentos antes de replicar. Este serviço apenas expõe o
 *       mecanismo ({@link #podeIgnorarPrazo}); a decisão de negócio sobre preservá-lo continua
 *       pendente.</li>
 * </ul>
 */
@Service
public class PrazoCancelamentoService {

    /** Nota Técnica SEFAZ que reduziu o prazo de 168h (7 dias) para 24h a partir desta data. */
    private static final LocalDate DATA_CORTE_NOTA_TECNICA_2011 = LocalDate.of(2011, 12, 28);
    private static final int PRAZO_HISTORICO_PRE_2011_HORAS = 168;

    /**
     * @param excecoesPorUf  {@code _PRAZONFECANCELAEXCE} já parseada (UF → horas); vazio/sem
     *                       entrada para a UF cai no prazo padrão
     */
    public int prazoEmHoras(LocalDate dataDocumento, String uf, int prazoPadraoHoras,
                             Map<String, Integer> excecoesPorUf) {
        if (!dataDocumento.isAfter(DATA_CORTE_NOTA_TECNICA_2011)) {
            return PRAZO_HISTORICO_PRE_2011_HORAS;
        }
        return excecoesPorUf.getOrDefault(uf, prazoPadraoHoras);
    }

    public boolean prazoExcedido(LocalDateTime dataHoraRetornoSefaz, int prazoHoras, LocalDateTime agora) {
        return Duration.between(dataHoraRetornoSefaz, agora).toHours() > prazoHoras;
    }

    /** {@code myat(sen_nome, regua("_PODECANLNFEHRS")) > 0} — ver achado de compliance na Javadoc da classe. */
    public boolean podeIgnorarPrazo(boolean usuarioNaListaDeExcecao) {
        return usuarioNaListaDeExcecao;
    }
}
