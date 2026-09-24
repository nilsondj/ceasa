package br.com.fastshop.gan.listacasamento.integracao.service;

import br.com.fastshop.gan.listacasamento.integracao.domain.RegistroStatusAf;
import br.com.fastshop.gan.listacasamento.integracao.repository.RegistroStatusAfRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Expurgo por idade de registros de {@code LSTSTATUS} já enviados. Ver
 * docs-claude/business-rules/11b-lista-casamento-integracao-site-servicos.md, seção 2.6.
 *
 * <p><b>Correção estrutural em relação ao legado</b> (achado 🔴 da Fase 2, §2.6): ambos os ramos de
 * {@code GeraStatusAF()} apagam registros com mais de 30 dias sem checar {@code ENVIADO}
 * (`internet.prg:5622,5652-5660`) — combinado com o bug de §2.4 (marcado "enviado" mesmo em falha) e
 * a ausência de retry real (§2.5), o efeito é perda silenciosa de eventos que nunca chegaram ao
 * site. Aqui o expurgo só atinge {@link RegistroStatusAf#isEnviado()}{@code  == true}; um registro
 * pendente nunca é apagado por idade — permanece na fila para {@code EnvioStatusAfService} até ser
 * confirmado.
 */
@Service
public class ExpurgoStatusAfService {

    private final RegistroStatusAfRepository repository;

    public ExpurgoStatusAfService(RegistroStatusAfRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public int expurgar(int diasRetencao) {
        LocalDateTime limite = LocalDateTime.now().minusDays(diasRetencao);
        List<RegistroStatusAf> expirados = repository.findByEnviadoTrueAndDataEnvioBefore(limite);
        repository.deleteAll(expirados);
        return expirados.size();
    }
}
