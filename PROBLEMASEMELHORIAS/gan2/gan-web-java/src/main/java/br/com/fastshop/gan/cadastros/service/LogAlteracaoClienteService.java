package br.com.fastshop.gan.cadastros.service;

import br.com.fastshop.gan.cadastros.domain.LogAlteracaoCliente;
import br.com.fastshop.gan.cadastros.repository.LogAlteracaoClienteRepository;
import java.time.LocalDateTime;
import java.util.Objects;
import org.springframework.stereotype.Service;

/**
 * Auditoria de alterações de cadastro de cliente — equivalente ao gatilho de bloqueio/desbloqueio
 * de {@code LOG_CLI} (`api-customer.prg:1980-2150`, {@code ToggleCustomerBlock}). Ver
 * docs-claude/business-rules/10c-crm-correios-normativos-diversos.md, seção 3.
 *
 * <p><b>Correções deliberadas dos dois bugs confirmados na Fase 2 (§3.2/§3.3):</b>
 * <ul>
 *   <li><b>Log não diferencial</b> — o legado gravava os 3 registros de log a cada chamada da
 *       API, mesmo bloqueando um cliente que já estava bloqueado (sem mudança real de estado).
 *       {@link #registrarSeMudou} só grava quando {@code valorAnterior} e {@code valorNovo}
 *       realmente diferem, mesmo comportamento diferencial que {@code monitorlc.prg} já usava
 *       corretamente para Lista de Casamento.</li>
 *   <li><b>Log gravado antes da confirmação da mutação real</b> — no legado, os 3 registros de
 *       {@code LOG_CLI} eram gravados e commitados <em>antes</em> de tentar o {@code rec_lock()}
 *       que efetivamente bloqueava/desbloqueava o cliente; se o lock falhasse, o log já
 *       commitado afirmava uma alteração que não ocorreu. Esta reescrita não separa as duas
 *       operações em transações distintas: quem chama {@link #registrarSeMudou} deve fazê-lo
 *       <b>depois</b> de aplicar a mutação no mesmo método/transação Spring
 *       ({@code @Transactional}) que persiste a entidade — uma falha em qualquer ponto reverte
 *       mutação e log juntos, ao contrário do legado.</li>
 * </ul>
 *
 * <p><b>Fora de escopo desta primeira versão</b>: os outros dois gatilhos que já geravam log no
 * legado (mudança de status de Pessoa Jurídica com justificativa obrigatória de 10+ caracteres, e
 * sincronização de dados de Lista de Casamento) não são portados — ver README. As mutações mais
 * usadas da API de cliente ({@code postCustomer}/{@code postCustomerAddress}/{@code postContacts})
 * não geravam log algum no legado (achado 🔴 da Fase 2); ampliar a cobertura de auditoria para
 * elas é uma decisão de negócio (possivelmente exigida por LGPD), não assumida aqui.
 */
@Service
public class LogAlteracaoClienteService {

    private final LogAlteracaoClienteRepository repository;

    public LogAlteracaoClienteService(LogAlteracaoClienteRepository repository) {
        this.repository = repository;
    }

    /**
     * @return {@code true} se um registro de log foi gravado (valores diferentes), {@code false}
     *         se não houve mudança real de estado
     */
    public boolean registrarSeMudou(String pessoaCodigo, String campo, String valorAnterior, String valorNovo,
                                     String usuario, String origem) {
        if (Objects.equals(valorAnterior, valorNovo)) {
            return false;
        }
        LogAlteracaoCliente log = new LogAlteracaoCliente();
        log.setPessoaCodigo(pessoaCodigo);
        log.setCampo(campo);
        log.setValorAnterior(valorAnterior);
        log.setValorNovo(valorNovo);
        log.setUsuario(usuario);
        log.setDataHora(LocalDateTime.now());
        log.setOrigem(origem);
        repository.save(log);
        return true;
    }
}
