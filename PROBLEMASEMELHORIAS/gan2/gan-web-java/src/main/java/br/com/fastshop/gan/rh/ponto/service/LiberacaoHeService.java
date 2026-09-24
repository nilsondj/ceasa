package br.com.fastshop.gan.rh.ponto.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.rh.ponto.domain.LiberacaoTac;
import br.com.fastshop.gan.rh.ponto.domain.LogLiberacaoHe;
import br.com.fastshop.gan.rh.ponto.domain.TipoLiberacaoTac;
import br.com.fastshop.gan.rh.ponto.repository.LiberacaoTacRepository;
import br.com.fastshop.gan.rh.ponto.repository.LogLiberacaoHeRepository;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;

/**
 * Libera hora extra para um funcionário — equivalente a {@code TAC_LiberarHE}
 * (`ganlib3.prg:54523-54631`). Ver
 * docs-claude/business-rules/10d-rh-ponto-eletronico-pontos-vendedor.md, seções 1.7-1.8.
 *
 * <p><b>Correção estrutural em relação ao legado</b>: a autorização por gerente é, no legado, uma
 * lista hardcoded de condições (`_desenv`, `GTE.REGION`, `_rh_cfg_tac`, usuário nível "0",
 * `SGANGER` da filial). Aqui a autorização é resolvida pelo chamador (camada web, via papéis do
 * Spring Security) e passada como {@code autorizadoPorGerente}, mesmo padrão já usado em outros
 * módulos desta reescrita (ex.: {@code AprovacaoNormaService}) — evita reintroduzir checagem de
 * login hardcoded.
 */
@Service
public class LiberacaoHeService {

    private final LiberacaoTacRepository liberacaoTacRepository;
    private final LogLiberacaoHeRepository logRepository;

    public LiberacaoHeService(LiberacaoTacRepository liberacaoTacRepository, LogLiberacaoHeRepository logRepository) {
        this.liberacaoTacRepository = liberacaoTacRepository;
        this.logRepository = logRepository;
    }

    /**
     * Autoliberação dentro da janela de tolerância — o próprio funcionário libera para si mesmo,
     * sem exigir autenticação de gerente (`cLoginLIB` já preenchido no legado).
     */
    public LiberacaoTac autoliberar(String cracha, String filial, LocalDateTime agora, int minutosAdicionais,
                                     String usuarioSolicitante) {
        return liberar(cracha, filial, agora, minutosAdicionais, usuarioSolicitante, true, true);
    }

    /** Liberação solicitada ao gerente, fora da janela de tolerância — exige autorização de gerente. */
    public LiberacaoTac liberarPorGerente(String cracha, String filial, LocalDateTime agora, int minutosAdicionais,
                                           String usuarioLiberador, boolean autorizadoPorGerente) {
        return liberar(cracha, filial, agora, minutosAdicionais, usuarioLiberador, autorizadoPorGerente, false);
    }

    private LiberacaoTac liberar(String cracha, String filial, LocalDateTime agora, int minutosAdicionais,
                                  String usuarioLiberador, boolean autorizado, boolean autoliberacao) {
        if (!autorizado) {
            throw new RegraNegocioException("Usuario nao autorizado para liberacao na filial " + filial + " !");
        }
        int minutoAgora = agora.getHour() * 60 + agora.getMinute();
        LiberacaoTac liberacao = new LiberacaoTac();
        liberacao.setTipo(TipoLiberacaoTac.HEX);
        liberacao.setCracha(cracha);
        liberacao.setFilial(filial);
        liberacao.setDataInicio(agora.toLocalDate());
        liberacao.setHoraInicioMinutos(minutoAgora);
        liberacao.setHoraFimMinutos(minutoAgora + minutosAdicionais);
        liberacao.setDataConfig(agora);
        liberacao.setUsuarioConfig(usuarioLiberador);
        liberacaoTacRepository.save(liberacao);

        logRepository.save(new LogLiberacaoHe(cracha, filial, agora, usuarioLiberador, minutosAdicionais, autoliberacao));
        return liberacao;
    }
}
