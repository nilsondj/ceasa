package br.com.fastshop.gan.assistenciatecnica.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.assistenciatecnica.domain.EventoFicha;
import br.com.fastshop.gan.assistenciatecnica.domain.FichaTecnica;
import br.com.fastshop.gan.assistenciatecnica.domain.LogFicha;
import br.com.fastshop.gan.assistenciatecnica.domain.StatusFicha;
import br.com.fastshop.gan.assistenciatecnica.repository.LogFichaRepository;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Arquivamento ({@code EATEC → EATEC_R}) e recuperação da ficha técnica — equivalente aos cinco
 * caminhos de arquivamento do legado (manual, WMS, NF de devolução/troca-garantia/outras-saídas) e
 * a {@code RecuperarFicha()}/{@code volta_status_eatec()} (`ganlib2.prg:81608-81654`,
 * `manut_eatec.prg:700-789`). Ver
 * docs-claude/business-rules/10a-assistencia-tecnica-devolucao-fornecedor.md, seções 7 e 7.4.
 *
 * <p><b>Correção deliberada</b>: como {@link #arquivar} é o único ponto de entrada para arquivar
 * uma ficha (chamado igualmente pelo caminho manual, pelo caminho WMS e pelos caminhos de NF), e
 * ele sempre delega a {@code GeraLogAtService}, a lacuna documentada na Fase 2 — arquivamento via
 * WMS no ramo Oracle sem gravar evento de log — não pode se repetir aqui: não existe caminho de
 * arquivamento nesta reescrita que não passe pelo log.
 */
@Service
public class ArquivamentoFichaService {

    private static final DateTimeFormatter FORMATO_DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    private final GeraLogAtService geraLogAtService;
    private final LogFichaRepository logFichaRepository;

    public ArquivamentoFichaService(GeraLogAtService geraLogAtService, LogFichaRepository logFichaRepository) {
        this.geraLogAtService = geraLogAtService;
        this.logFichaRepository = logFichaRepository;
    }

    /**
     * @throws RegraNegocioException se a ficha já estiver arquivada
     */
    public void arquivar(FichaTecnica ficha, EventoFicha evento, StatusFicha status, String observacao,
                          String usuario) {
        if (ficha.isArquivada()) {
            throw new RegraNegocioException("Ficha tecnica ja esta arquivada");
        }
        geraLogAtService.registrarEvento(ficha, evento, status, observacao, usuario);
        ficha.setArquivada(true);
        ficha.setDataDestino(LocalDateTime.now());
    }

    /**
     * Reverte a ficha para {@code EATEC} e regrava, como um novo evento, o penúltimo par
     * (status, evento) do histórico — o estado da ficha imediatamente antes do arquivamento.
     *
     * @throws RegraNegocioException se a ficha não estiver arquivada, ou não houver histórico
     *         suficiente para determinar o estado anterior
     */
    public void recuperar(FichaTecnica ficha, String usuario, String observacaoCustomizada) {
        if (!ficha.isArquivada()) {
            throw new RegraNegocioException("Ficha tecnica nao esta arquivada");
        }
        List<LogFicha> historico = logFichaRepository.findByFichaOrderBySequenciaDesc(ficha);
        if (historico.size() < 2) {
            throw new RegraNegocioException("Nao ha historico suficiente para recuperar a ficha");
        }
        LogFicha penultimo = historico.get(1);

        ficha.setArquivada(false);
        ficha.setDataDestino(null);

        String observacao = observacaoCustomizada != null && !observacaoCustomizada.isBlank()
                ? observacaoCustomizada
                : "FICHA RECUPERADA POR " + usuario + " EM " + LocalDateTime.now().format(FORMATO_DATA_HORA);

        geraLogAtService.registrarEvento(ficha, penultimo.getEvento(), penultimo.getStatus(), observacao, usuario);
    }
}
