package br.com.fastshop.gan.assistenciatecnica.service;

import br.com.fastshop.gan.assistenciatecnica.domain.EventoFicha;
import br.com.fastshop.gan.assistenciatecnica.domain.FichaTecnica;
import br.com.fastshop.gan.assistenciatecnica.domain.LogFicha;
import br.com.fastshop.gan.assistenciatecnica.domain.StatusFicha;
import br.com.fastshop.gan.assistenciatecnica.repository.LogFichaRepository;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Motor único de transição de estado da ficha técnica — equivalente a {@code GeraLogAT()}
 * (`ganlib2.prg:76782-76953`). <b>Toda</b> mudança de status/evento relevante deve passar por
 * aqui — os demais serviços deste módulo (triagem, orçamento, arquivamento) nunca escrevem
 * {@link StatusFicha} diretamente na ficha, sempre delegam a este serviço. Ver
 * docs-claude/business-rules/10a-assistencia-tecnica-devolucao-fornecedor.md, seção 1.2.
 *
 * <p><b>Correção deliberada (achado 🟡 da Fase 2, §7.2/validação humana #3)</b>: no legado, o
 * caminho de arquivamento via WMS (saída física da rua D) no ramo Oracle **não chama**
 * {@code GeraLogAt()} — fichas fechadas por esse gatilho não deixam evento no log, diferente do
 * ramo DBF (que chamava corretamente) e diferente de todos os outros quatro caminhos de
 * arquivamento. Como esta reescrita centraliza toda escrita de {@code EATEC_LOG} neste único
 * serviço, essa classe de lacuna é estruturalmente impossível — todo arquivamento (ver
 * {@code ArquivamentoFichaService}) obrigatoriamente grava um evento.
 */
@Service
public class GeraLogAtService {

    private final LogFichaRepository logFichaRepository;

    public GeraLogAtService(LogFichaRepository logFichaRepository) {
        this.logFichaRepository = logFichaRepository;
    }

    /**
     * @param ficha       a ficha cujo status será atualizado
     * @param evento      o evento (o "porquê" da mudança)
     * @param novoStatus  o novo {@link StatusFicha}
     * @param observacao  texto livre da ocorrência
     * @param usuario     usuário responsável pela mudança
     * @return a nova linha de log gravada
     */
    @Transactional
    public LogFicha registrarEvento(FichaTecnica ficha, EventoFicha evento, StatusFicha novoStatus,
                                     String observacao, String usuario) {
        LocalDateTime agora = LocalDateTime.now();

        // Pré-condição: `ficha` precisa já ter um id persistido antes desta chamada -- caso
        // contrário o Hibernate lança TransientObjectException ao tentar montar o parâmetro da
        // consulta abaixo (bug real confirmado em CriacaoFichaService#criar, que agora salva a
        // ficha antes de chamar este método pela primeira vez).
        Optional<LogFicha> ultimoLog = logFichaRepository.findFirstByFichaOrderBySequenciaDesc(ficha);
        int proximaSequencia = ultimoLog.map(l -> l.getSequencia() + 1).orElse(1);
        ultimoLog.ifPresent(log -> {
            if (log.getDataFim() == null) {
                log.setDataFim(agora);
            }
        });

        LogFicha novoLog = new LogFicha();
        novoLog.setFicha(ficha);
        novoLog.setSequencia(proximaSequencia);
        novoLog.setEvento(evento);
        novoLog.setStatus(novoStatus);
        novoLog.setObservacao(observacao);
        novoLog.setDataInicio(agora);
        novoLog.setUsuario(usuario);
        if (novoStatus == StatusFicha.ENCERRADA) {
            novoLog.setDataFim(agora);
        }
        logFichaRepository.save(novoLog);

        ficha.setStatusFicha(novoStatus);
        return novoLog;
    }
}
