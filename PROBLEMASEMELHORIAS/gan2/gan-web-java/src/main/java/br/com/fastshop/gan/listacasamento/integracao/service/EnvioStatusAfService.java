package br.com.fastshop.gan.listacasamento.integracao.service;

import br.com.fastshop.gan.listacasamento.integracao.domain.RegistroStatusAf;
import br.com.fastshop.gan.listacasamento.integracao.repository.RegistroStatusAfRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Drena a fila {@code LSTSTATUS} — equivalente a {@code GeraStatusAF()} (`internet.prg:5602-5662`).
 * Ver docs-claude/business-rules/11b-lista-casamento-integracao-site-servicos.md, seções 2.4-2.6.
 *
 * <p>{@link SiteAfWebServiceClient} não tem bean Spring registrado nesta versão (sem implementação
 * real do endpoint SOAP) — por isso é recebido por parâmetro, não injetado no construtor, seguindo o
 * mesmo padrão de {@code GestaoCreditosClient}/{@code BloqueioListaService}.
 *
 * <p><b>Correções estruturais em relação ao legado</b> (achados 🔴 da Fase 2, §2.4-2.5): o legado
 * marca {@code ENVIADO='S'} incondicionalmente após chamar {@code GeraXML()}, descartando seu
 * retorno (`internet.prg:5616-5619`), e o único mecanismo de retry existente para este tipo de XML
 * ({@code pend_gan}/{@code "AUTO_FAT"}) é explicitamente desativado por `monitorlc.prg:1427-1432`.
 * Aqui, {@link RegistroStatusAf#isEnviado()} só vira {@code true} quando
 * {@link SiteAfWebServiceClient#enviar(RegistroStatusAf)} retorna {@code true}; uma falha incrementa
 * {@link RegistroStatusAf#getTentativasEnvio()} e o registro permanece na fila para nova tentativa.
 */
@Service
public class EnvioStatusAfService {

    private final RegistroStatusAfRepository repository;

    public EnvioStatusAfService(RegistroStatusAfRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public void drenarFila(SiteAfWebServiceClient client) {
        List<RegistroStatusAf> pendentes = repository.findByEnviadoFalseOrderByDataCriacaoAsc();
        for (RegistroStatusAf registro : pendentes) {
            enviarUm(registro, client);
        }
    }

    private void enviarUm(RegistroStatusAf registro, SiteAfWebServiceClient client) {
        LocalDateTime agora = LocalDateTime.now();
        boolean sucesso = client.enviar(registro);
        if (sucesso) {
            registro.setEnviado(true);
            registro.setDataEnvio(agora);
        } else {
            registro.setTentativasEnvio(registro.getTentativasEnvio() + 1);
            registro.setDataUltimaTentativa(agora);
        }
        repository.save(registro);
    }
}
