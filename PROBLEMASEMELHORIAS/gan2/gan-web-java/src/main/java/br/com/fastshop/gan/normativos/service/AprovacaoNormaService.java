package br.com.fastshop.gan.normativos.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.normativos.domain.EstagioNorma;
import br.com.fastshop.gan.normativos.domain.NormaInterna;
import br.com.fastshop.gan.normativos.domain.SlotAprovador;
import br.com.fastshop.gan.normativos.domain.TipoNorma;
import br.com.fastshop.gan.normativos.domain.VotoAprovador;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Fluxo de aprovação de Circular/Boletim Normativo — equivalente às rotinas {@code rg_1} a
 * {@code rg_11} de `gan_rgp.prg`. Ver
 * docs-claude/business-rules/10c-crm-correios-normativos-diversos.md, seção 8.
 *
 * <p><b>Correções deliberadas dos 5 bugs confirmados na Fase 2 (§8.4):</b>
 * <ul>
 *   <li><b>Bug A</b> (voto pendente mascara reprovação anterior) — {@link #recalcularResultado}
 *       interrompe a varredura assim que encontra um voto {@code REPROVADO} (`break`), em vez de
 *       continuar e deixar um slot pendente posterior sobrescrever o resultado para "pendente".</li>
 *   <li><b>Bug B</b> (mensagem de reprovação sempre cita "Circular Normativa") — corrigido
 *       estruturalmente: {@link TipoNorma#getDescricao()} é a única fonte do texto, não há dois
 *       literais para divergir (ver Javadoc de {@link br.com.fastshop.gan.normativos.domain.TipoNorma}).</li>
 *   <li><b>Bug C</b> (reset incompleto de aprovadores 6/7 ao reabrir para edição) — corrigido
 *       estruturalmente: {@link #reabrirParaNovaEdicao} limpa a lista inteira de aprovadores, não
 *       5 de 7 campos discretos (ver Javadoc de {@link SlotAprovador}).</li>
 *   <li><b>Bug D</b> (compara nova data de vigência contra a data antiga de divulgação) —
 *       {@link #atualizarDatasVigenciaDivulgacao} compara cada campo contra seu próprio valor
 *       anterior.</li>
 *   <li><b>Bug E</b> / achado #11 (aprovador de Excelência Operacional e a trava de edição de
 *       datas hardcoded para o login {@code "ORLANDO"}) — substituído por um parâmetro booleano
 *       que quem chama resolve a partir do papel/grupo do usuário autenticado (mesmo padrão já
 *       usado em {@code AprovacaoTrocaService}, módulo Trocas), reativando a trava que estava
 *       comentada no legado.</li>
 * </ul>
 */
@Service
public class AprovacaoNormaService {

    /**
     * @throws RegraNegocioException se a norma não estiver em {@link EstagioNorma#ELABORADA} ou
     *         o usuário não for o autor
     */
    public void enviarParaExcelenciaOperacional(NormaInterna norma, String usuario) {
        exigirEstagio(norma, EstagioNorma.ELABORADA);
        if (!norma.getAutor().equals(usuario)) {
            throw new RegraNegocioException(usuario + " nao pode alterar esta " + norma.getTipo().getDescricao() + " !");
        }
        norma.setEstagio(EstagioNorma.ENVIADA_EXCELENCIA_OPERACIONAL);
    }

    /**
     * @param nomesAprovadores até 7 nomes, em ordem — não pode haver posição vazia seguida de
     *                          posição preenchida (equivalente à validação de preenchimento
     *                          sequencial do legado)
     * @param usuarioExcelenciaOperacional papel de Excelência Operacional (substitui o login
     *                          hardcoded {@code "ORLANDO"} do legado)
     * @throws RegraNegocioException se a norma não estiver em
     *         {@link EstagioNorma#ENVIADA_EXCELENCIA_OPERACIONAL}, o usuário não tiver o papel de
     *         Excelência Operacional, a lista estiver vazia/tiver mais de 7 nomes, ou houver uma
     *         posição vazia seguida de uma preenchida
     */
    public void encaminharParaAprovadoresTecnicos(NormaInterna norma, List<String> nomesAprovadores,
                                                   boolean usuarioExcelenciaOperacional) {
        exigirEstagio(norma, EstagioNorma.ENVIADA_EXCELENCIA_OPERACIONAL);
        if (!usuarioExcelenciaOperacional) {
            throw new RegraNegocioException("Voce nao pode acessar esta rotina. Favor contatar o Sr. Orlando.");
        }
        if (nomesAprovadores == null || nomesAprovadores.isEmpty() || nomesAprovadores.size() > NormaInterna.MAXIMO_APROVADORES) {
            throw new RegraNegocioException("Informe de 1 a " + NormaInterna.MAXIMO_APROVADORES + " aprovadores tecnicos");
        }
        boolean encontrouVazio = false;
        for (String nome : nomesAprovadores) {
            boolean vazio = nome == null || nome.isBlank();
            if (vazio) {
                encontrouVazio = true;
            } else if (encontrouVazio) {
                throw new RegraNegocioException("Aprovadores devem ser preenchidos em ordem, sem posicoes vazias");
            }
        }

        norma.getAprovadores().clear();
        nomesAprovadores.stream()
                .filter(nome -> nome != null && !nome.isBlank())
                .forEach(nome -> norma.getAprovadores().add(new SlotAprovador(nome)));
        norma.setEstagio(EstagioNorma.AGUARDANDO_APROVADORES_TECNICOS);
    }

    /**
     * @throws RegraNegocioException se a norma não estiver aguardando aprovadores técnicos, ou o
     *         nome informado não corresponder a nenhum aprovador designado
     */
    public void votar(NormaInterna norma, String nomeAprovador, boolean aprovado) {
        exigirEstagio(norma, EstagioNorma.AGUARDANDO_APROVADORES_TECNICOS);
        SlotAprovador slot = norma.getAprovadores().stream()
                .filter(s -> nomeAprovador.equals(s.getNome()))
                .findFirst()
                .orElseThrow(() -> new RegraNegocioException(nomeAprovador + " nao e aprovador tecnico designado desta norma"));

        slot.setVoto(aprovado ? VotoAprovador.APROVADO : VotoAprovador.REPROVADO);
        slot.setDataVoto(LocalDate.now());
        recalcularResultado(norma);
    }

    /**
     * Correção do Bug A: assim que um slot preenchido tem voto {@code REPROVADO}, o resultado é
     * definitivo — slots pendentes posteriores não podem mais mascarar essa reprovação.
     */
    private void recalcularResultado(NormaInterna norma) {
        VotoAprovador resultado = VotoAprovador.APROVADO;
        for (SlotAprovador slot : norma.getAprovadores()) {
            if (slot.getNome() == null || slot.getNome().isBlank()) {
                continue;
            }
            if (slot.getVoto() == VotoAprovador.REPROVADO) {
                resultado = VotoAprovador.REPROVADO;
                break;
            }
            if (slot.getVoto() == VotoAprovador.PENDENTE) {
                resultado = VotoAprovador.PENDENTE;
            }
        }

        if (resultado == VotoAprovador.APROVADO) {
            if (norma.getDataVigencia() == null || norma.getDataDivulgacao() == null) {
                throw new RegraNegocioException(norma.getTipo().getDescricao()
                        + " nao pode ser aprovada falta data de divulgacao ou vigencia !");
            }
            norma.setEstagio(EstagioNorma.APROVADA);
        } else if (resultado == VotoAprovador.REPROVADO) {
            norma.setEstagio(EstagioNorma.ELABORADA);
        }
        // PENDENTE: permanece em AGUARDANDO_APROVADORES_TECNICOS, nenhuma mudança de estágio.
    }

    /** Correção do Bug B: o texto vem de {@link TipoNorma#getDescricao()}, nunca hardcoded. */
    public String mensagemResultado(NormaInterna norma) {
        return switch (norma.getEstagio()) {
            case APROVADA -> norma.getTipo().getDescricao() + " aprovada status AP";
            case ELABORADA -> norma.getTipo().getDescricao() + " recusada status EL";
            default -> null;
        };
    }

    /**
     * @param usuarioAutorizado equivalente a estar em {@code _desenv}/{@code _excelencia} ou ser
     *                          {@code master}
     * @throws RegraNegocioException se a norma não estiver {@link EstagioNorma#APROVADA} ou o
     *         usuário não for autorizado
     */
    public void reabrirParaNovaEdicao(NormaInterna norma, boolean usuarioAutorizado) {
        exigirEstagio(norma, EstagioNorma.APROVADA);
        if (!usuarioAutorizado) {
            throw new RegraNegocioException("Voce nao pode acessar esta rotina. Favor contatar o Sr. Orlando.");
        }
        norma.setVersao(norma.getVersao() + 1);
        norma.getAprovadores().clear();
        norma.setEstagio(EstagioNorma.ELABORADA);
    }

    /**
     * Correção do Bug D: compara cada data nova contra seu próprio valor anterior (não ambas
     * contra a divulgação antiga, como no legado). Correção do Bug E: exige
     * {@code usuarioAutorizado} (a trava correspondente estava comentada/desativada no legado).
     *
     * @throws RegraNegocioException se a norma não estiver aguardando aprovadores técnicos, ou o
     *         usuário não for autorizado
     */
    public void atualizarDatasVigenciaDivulgacao(NormaInterna norma, LocalDate novaDataVigencia,
                                                  LocalDate novaDataDivulgacao, boolean usuarioAutorizado) {
        exigirEstagio(norma, EstagioNorma.AGUARDANDO_APROVADORES_TECNICOS);
        if (!usuarioAutorizado) {
            throw new RegraNegocioException("Voce nao pode acessar esta rotina. Favor contatar o Sr. Orlando.");
        }
        if (novaDataVigencia == null || novaDataDivulgacao == null) {
            return;
        }
        boolean divulgacaoMudou = !novaDataDivulgacao.equals(norma.getDataDivulgacao());
        boolean vigenciaMudou = !novaDataVigencia.equals(norma.getDataVigencia());
        if (divulgacaoMudou && vigenciaMudou) {
            norma.setDataVigencia(novaDataVigencia);
            norma.setDataDivulgacao(novaDataDivulgacao);
        }
    }

    private void exigirEstagio(NormaInterna norma, EstagioNorma esperado) {
        if (norma.getEstagio() != esperado) {
            throw new RegraNegocioException("Norma nao esta no estagio " + esperado + " (atual: " + norma.getEstagio() + ")");
        }
    }
}
