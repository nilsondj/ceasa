package br.com.fastshop.gan.listacasamento.integracao.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.fastshop.gan.cadastros.GanCadastrosApplication;
import br.com.fastshop.gan.cadastros.domain.Usuario;
import br.com.fastshop.gan.cadastros.repository.UsuarioRepository;
import br.com.fastshop.gan.cadastros.security.JwtService;
import br.com.fastshop.gan.listacasamento.domain.ItemListaCasamento;
import br.com.fastshop.gan.listacasamento.domain.ListaCasamento;
import br.com.fastshop.gan.listacasamento.integracao.domain.RegistroStatusAf;
import br.com.fastshop.gan.listacasamento.integracao.repository.RegistroStatusAfRepository;
import br.com.fastshop.gan.listacasamento.repository.ItemListaCasamentoRepository;
import br.com.fastshop.gan.listacasamento.repository.ListaCasamentoRepository;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Testes de comportamento de negócio para {@code RegistroStatusAfController} — fecha o módulo
 * Lista de Casamento (homologação/integração), junto com {@code HomologacaoCodigoBarrasControllerIT}.
 *
 * <p>{@code registrarComItemEListaPersisteDeVerdadeEmTransacoesSeparadas} usa
 * {@code TestTransaction} deliberadamente: o controller acessa {@code item.getLista().getId()}
 * sobre um {@code ItemListaCasamento} buscado numa transação e usado logo em seguida — o único
 * outro ponto do código que faz isso ({@code RegistroStatusAfController} propriamente) foi a
 * "6ª achado, de baixa confiança" da auditoria dedicada de 47 controllers (não corrigido, só
 * classificado como seguro por raciocínio: acesso a `.getId()` de um proxy lazy não dispara
 * `LazyInitializationException`, é uma otimização conhecida do Hibernate). Este teste comprova
 * esse raciocínio empiricamente, forçando uma fronteira de transação real entre a leitura do item
 * e a chamada do controller, em vez de apenas confiar na análise estática.
 *
 * <p><b>Armadilha de limpeza com {@code TestTransaction}</b>: {@code TestTransaction.start()}
 * sempre abre a transação com a disposição padrão (rollback), mesmo depois de um
 * {@code flagForCommit()} anterior — sem chamar {@code flagForCommit()} de novo antes de encerrar,
 * os {@code delete} do bloco {@code finally} eram desfeitos no rollback automático de fim de
 * teste, deixando o registro inserido (comitado pelo {@code flagForCommit()} original) órfão no
 * banco para o resto da suíte. Passou despercebido enquanto os testes rodavam isolados; só apareceu
 * como falha em {@code pendentesRetornaApenasOsAindaNaoEnviados} (outro método desta mesma classe)
 * ao rodar a suíte completa, quando o id auto-gerado do item de teste colidiu com um dos valores
 * literais usados naquele outro teste. Corrigido replicando o padrão já usado em
 * {@code TrocaControllerIT}/{@code CadastrosControllerIT}/{@code EstoqueControllerIT}: encerrar o
 * bloco de limpeza com {@code TestTransaction.flagForCommit(); TestTransaction.end();}.
 */
@SpringBootTest(classes = GanCadastrosApplication.class)
@AutoConfigureMockMvc
@Transactional
class RegistroStatusAfControllerIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private ItemListaCasamentoRepository itemRepository;

    @Autowired
    private ListaCasamentoRepository listaRepository;

    @Autowired
    private RegistroStatusAfRepository registroStatusAfRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private String token(String codigo) {
        Usuario usuario = new Usuario();
        usuario.setCodigo(codigo);
        usuario.setNomeReal("Usuário " + codigo);
        usuario.setSenhaHash(passwordEncoder.encode("Senha@123"));
        usuario.setGrupo("VENDEDOR");
        usuario.setFilial("14");
        usuario.setDesligado(false);
        usuarioRepository.saveAndFlush(usuario);
        return jwtService.gerarToken(codigo);
    }

    private long criarItem(String codigoProduto, String codigoSite) {
        ListaCasamento lista = new ListaCasamento();
        lista.setCodigoNoivo("CPF_NOIVO_" + codigoProduto);
        lista.setCodigoNoiva("CPF_NOIVA_" + codigoProduto);
        lista.setDataCasamento(java.time.LocalDate.now().plusDays(30));
        lista.setDataEncerramento(java.time.LocalDate.now().plusDays(40));
        lista.setCodigoSite(codigoSite);
        listaRepository.saveAndFlush(lista);

        ItemListaCasamento item = new ItemListaCasamento();
        item.setLista(lista);
        item.setCodigoProduto(codigoProduto);
        item.setSequencia(1);
        return itemRepository.saveAndFlush(item).getId();
    }

    @Test
    void registrarComItemEListaPersisteDeVerdadeEmTransacoesSeparadas() throws Exception {
        String token = token("RSA01");
        long itemId = criarItem("PROD001", "SITE001");

        TestTransaction.flagForCommit();
        TestTransaction.end();
        try {
            mockMvc.perform(post("/api/lista-casamento/itens/" + itemId + "/status-af")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"codigoStatus":"1"}
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("CONFIRMADA"))
                    .andExpect(jsonPath("$.codigoListaSite").value("SITE001"));

            TestTransaction.start();
            java.util.List<RegistroStatusAf> registros = registroStatusAfRepository.findByEnviadoFalseOrderByDataCriacaoAsc();
            assertThat(registros).anyMatch(r -> r.getItemListaId().equals(itemId));
        } finally {
            if (!TestTransaction.isActive()) {
                TestTransaction.start();
            }
            registroStatusAfRepository.findByEnviadoFalseOrderByDataCriacaoAsc().stream()
                    .filter(r -> r.getItemListaId().equals(itemId))
                    .forEach(registroStatusAfRepository::delete);
            itemRepository.findById(itemId).ifPresent(itemRepository::delete);
            TestTransaction.flagForCommit();
            TestTransaction.end();
        }
    }

    @Test
    void registrarComItemInexistenteRetorna422() throws Exception {
        String token = token("RSA02");

        mockMvc.perform(post("/api/lista-casamento/itens/999999/status-af")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"codigoStatus":"1"}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void pendentesRetornaApenasOsAindaNaoEnviados() throws Exception {
        String token = token("RSA03");

        RegistroStatusAf naoEnviado = new RegistroStatusAf();
        naoEnviado.setItemListaId(1L);
        naoEnviado.setStatus(br.com.fastshop.gan.listacasamento.integracao.domain.StatusEventoAf.CONFIRMADA);
        naoEnviado.setDataCriacao(LocalDateTime.now());
        naoEnviado.setEnviado(false);
        registroStatusAfRepository.saveAndFlush(naoEnviado);

        RegistroStatusAf jaEnviado = new RegistroStatusAf();
        jaEnviado.setItemListaId(2L);
        jaEnviado.setStatus(br.com.fastshop.gan.listacasamento.integracao.domain.StatusEventoAf.CONFIRMADA);
        jaEnviado.setDataCriacao(LocalDateTime.now());
        jaEnviado.setEnviado(true);
        registroStatusAfRepository.saveAndFlush(jaEnviado);

        mockMvc.perform(get("/api/lista-casamento/status-af/pendentes")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.itemListaId == 1)]").exists())
                .andExpect(jsonPath("$[?(@.itemListaId == 2)]").doesNotExist());
    }
}
