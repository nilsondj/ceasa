package br.com.fastshop.gan.parametros.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.parametros.domain.ContadorSequencia;
import br.com.fastshop.gan.parametros.domain.ParametroFilial;
import br.com.fastshop.gan.parametros.domain.TipoDocumentoId;
import br.com.fastshop.gan.parametros.repository.ContadorSequenciaRepository;
import br.com.fastshop.gan.parametros.repository.ParametroFilialRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gera e reserva o próximo identificador de um documento — equivalente a {@code PegaId()}
 * (`ganlib2.prg:10936-11903`). Ver docs-claude/business-rules/08a-parametros-sparamto.md.
 *
 * <p><b>Correções deliberadas em relação ao legado:</b>
 * <ul>
 *   <li>O caminho legado do contador (`SPARAMTO`) usava {@code RLock()} num {@code do while .t.}
 *       sem timeout, podendo travar indefinidamente se o processo detentor do lock morresse sem
 *       liberar (achado explícito da Fase 2). Aqui, o lock pessimista via JPA
 *       ({@code ParametroFilialRepository#buscarComLock}) usa o timeout padrão do banco/driver em
 *       vez de espera indefinida.</li>
 *   <li>{@link TipoDocumentoId#NFS2} não tinha, no legado, nenhuma proteção contra estouro do
 *       contador ("incremento simples, sem rollover" — achado explícito da Fase 2, sinalizado
 *       como candidato a corrupção de dado). Esta reescrita aplica a ele a mesma proteção de
 *       reinício em 1 já usada por {@code NFSERVICO}/{@code NFCE} no legado — mudança de
 *       comportamento que precisa de validação do time de negócio (ver README).</li>
 * </ul>
 *
 * <p><b>Fora de escopo desta primeira versão</b>: o pool {@code FREMCONT} de números reservados
 * para filiais CD (63/Caj3) quando {@link TipoDocumentoId#DOCINT} estoura — aqui, estourar sempre
 * aborta com a mensagem do legado, independentemente da filial. A rotação de letra-prefixo
 * ({@code PLETRAP}/{@code PLETRAS}, código de cliente) e o reaproveitamento de números de pedido
 * (`pedido_vago`) também não são portados.
 */
@Service
public class GeradorIdService {

    private static final String MENSAGEM_DOCINT_ESTOURADO =
            "Avise o Suporte Tecnico de TI sequencia de documento interno estourada, doc.NAO PROCESSADO!!!";

    private final ParametroFilialRepository parametroFilialRepository;
    private final ContadorSequenciaRepository contadorSequenciaRepository;
    private final ConsultaIdService consultaIdService;
    private final RotacaoSerieService rotacaoSerieService;

    public GeradorIdService(ParametroFilialRepository parametroFilialRepository,
                             ContadorSequenciaRepository contadorSequenciaRepository,
                             ConsultaIdService consultaIdService, RotacaoSerieService rotacaoSerieService) {
        this.parametroFilialRepository = parametroFilialRepository;
        this.contadorSequenciaRepository = contadorSequenciaRepository;
        this.consultaIdService = consultaIdService;
        this.rotacaoSerieService = rotacaoSerieService;
    }

    /**
     * @throws RegraNegocioException se a filial não estiver cadastrada em {@code ParametroFilial},
     *         ou se o contador estourar para um tipo que aborta em vez de reiniciar
     *         ({@link TipoDocumentoId#DOCINT})
     */
    @Transactional
    public long gerarProximoId(TipoDocumentoId tipo, Integer empresa, String filial) {
        ParametroFilial parametro = parametroFilialRepository.buscarComLock(empresa, filial)
                .orElseThrow(() -> new RegraNegocioException(
                        "Nao foi encontrado o registro dos parametros da filial " + filial + ". Avise o CPD..."));

        boolean usaSequence = consultaIdService.usaSequence(tipo);
        ContadorSequencia contador = null;
        long valorAtual;
        if (usaSequence) {
            contador = contadorSequenciaRepository.buscarComLock(tipo, filial).orElse(null);
            valorAtual = contador != null ? contador.getValor() : 0L;
        } else {
            valorAtual = parametro.getContador(tipo);
        }

        if (tipo.isComSerieRotacao() && valorAtual + 1 > tipo.getLimite()) {
            parametro.setPserie(rotacaoSerieService.proximaSerie(parametro.getPserie()));
            parametro.setPserienfe(rotacaoSerieService.proximaSerie(parametro.getPserienfe()));
            // No caminho legado, zera o contador explicitamente; no caminho sequence, a sequence
            // segue seu próprio ciclo (aqui, o wrap-to-1 abaixo cumpre o mesmo papel).
            if (!usaSequence) {
                valorAtual = 0;
            }
        }

        long novoValor = valorAtual + 1;
        if (novoValor > tipo.getLimite()) {
            if (tipo.isAbortaAoInvesDeReiniciar()) {
                throw new RegraNegocioException(MENSAGEM_DOCINT_ESTOURADO);
            }
            novoValor = 1;
        }

        if (usaSequence) {
            if (contador == null) {
                contador = new ContadorSequencia(tipo, filial);
            }
            contador.setValor(novoValor);
            contadorSequenciaRepository.save(contador);
        } else {
            parametro.setContador(tipo, novoValor);
        }
        parametroFilialRepository.save(parametro);
        return novoValor;
    }
}
