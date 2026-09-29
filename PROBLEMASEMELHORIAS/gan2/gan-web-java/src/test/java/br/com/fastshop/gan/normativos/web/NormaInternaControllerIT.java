package br.com.fastshop.gan.normativos.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.fastshop.gan.cadastros.GanCadastrosApplication;
import br.com.fastshop.gan.cadastros.domain.Usuario;
import br.com.fastshop.gan.cadastros.repository.UsuarioRepository;
import br.com.fastshop.gan.cadastros.security.JwtService;
import br.com.fastshop.gan.normativos.domain.EstagioNorma;
import br.com.fastshop.gan.normativos.domain.NormaInterna;
import br.com.fastshop.gan.normativos.repository.NormaInternaRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
 * Regressão do bug encontrado pela auditoria dedicada: todo endpoint de
 * {@code NormaInternaController} monta a resposta via {@code NormaResponse.de(norma)}, que lê
 * {@code norma.getAprovadores()} — uma {@code @ElementCollection} que era LAZY por padrão. Como
 * nenhum método do controller (nem os serviços de {@code AprovacaoNormaService}) é
 * {@code @Transactional}, a entidade chega desanexada nesse ponto (`open-in-view=false`) e o
 * acesso à coleção lançava {@code LazyInitializationException} em praticamente toda chamada real
 * — inclusive um {@code GET} simples logo após criar a norma. Corrigido tornando a coleção
 * {@code fetch = EAGER} em {@link NormaInterna} (pequena por natureza, no máximo 7 itens).
 *
 * <p>Os testes de mutação usam {@link TestTransaction} para reproduzir a fronteira real de
 * produção entre a criação e as chamadas seguintes, na mesma disciplina de
 * {@code CadastrosControllerIT}/{@code EstoqueControllerIT}.
 */
@SpringBootTest(classes = GanCadastrosApplication.class)
@AutoConfigureMockMvc
@Transactional
class NormaInternaControllerIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private NormaInternaRepository normaInternaRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private String token(String codigo, String grupo) {
        Usuario usuario = new Usuario();
        usuario.setCodigo(codigo);
        usuario.setNomeReal("Usuário " + codigo);
        usuario.setSenhaHash(passwordEncoder.encode("Senha@123"));
        usuario.setGrupo(grupo);
        usuario.setFilial("14");
        usuario.setDesligado(false);
        usuarioRepository.saveAndFlush(usuario);
        return jwtService.gerarToken(codigo);
    }

    @Test
    void buscarNormaRecemCriadaNaoLancaLazyInitializationException() throws Exception {
        String token = token("NORM01", "GERENTE");

        String respostaCriacao = mockMvc.perform(post("/api/normativos/normas")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tipo":"CIRCULAR","titulo":"Norma de teste","autor":"NORM01"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.aprovadores").isArray())
                .andReturn().getResponse().getContentAsString();
        long normaId = objectMapper.readTree(respostaCriacao).get("id").asLong();

        // Quebra a transação de teste antes do GET — com @Transactional na classe inteira, a
        // criação e a busca ficariam na mesma sessão física já aberta e a coleção nunca ficaria
        // de fato desanexada, mascarando o bug (mesma armadilha documentada em
        // CadastrosControllerIT#bloquearPersisteOBloqueioDeVerdade).
        TestTransaction.flagForCommit();
        TestTransaction.end();
        try {
            mockMvc.perform(get("/api/normativos/normas/" + normaId)
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.aprovadores").isArray())
                    .andExpect(jsonPath("$.estagio").value("ELABORADA"));
        } finally {
            if (!TestTransaction.isActive()) {
                TestTransaction.start();
            }
            normaInternaRepository.deleteById(normaId);
            usuarioRepository.deleteById("NORM01");
            TestTransaction.flagForCommit();
            TestTransaction.end();
        }
    }

    @Test
    void fluxoDeAprovacaoCompletoPersisteDeVerdadeEntreChamadas() throws Exception {
        String token = token("NORM02", "GERENTE");

        String respostaCriacao = mockMvc.perform(post("/api/normativos/normas")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tipo":"CIRCULAR","titulo":"Norma para aprovação","autor":"NORM02"}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long normaId = objectMapper.readTree(respostaCriacao).get("id").asLong();

        TestTransaction.flagForCommit();
        TestTransaction.end();
        try {
            mockMvc.perform(post("/api/normativos/normas/" + normaId + "/enviar-excelencia")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estagio").value("ENVIADA_EXCELENCIA_OPERACIONAL"));

            mockMvc.perform(post("/api/normativos/normas/" + normaId + "/encaminhar-aprovadores")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"nomesAprovadores":["Aprovador A","Aprovador B"],
                                     "usuarioExcelenciaOperacional":true}
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.aprovadores.length()").value(2))
                    .andExpect(jsonPath("$.estagio").value("AGUARDANDO_APROVADORES_TECNICOS"));

            mockMvc.perform(post("/api/normativos/normas/" + normaId + "/datas")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"dataVigencia":"2026-12-01","dataDivulgacao":"2026-11-15",
                                     "usuarioAutorizado":true}
                                    """))
                    .andExpect(status().isOk());

            mockMvc.perform(post("/api/normativos/normas/" + normaId + "/votar")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"nomeAprovador":"Aprovador A","aprovado":true}
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estagio").value("AGUARDANDO_APROVADORES_TECNICOS"));

            mockMvc.perform(post("/api/normativos/normas/" + normaId + "/votar")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"nomeAprovador":"Aprovador B","aprovado":true}
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estagio").value("APROVADA"));

            TestTransaction.start();
            NormaInterna relida = normaInternaRepository.findById(normaId).orElseThrow();
            assertThat(relida.getEstagio()).isEqualTo(EstagioNorma.APROVADA);
            assertThat(relida.getAprovadores()).hasSize(2);
            assertThat(relida.getAprovadores()).allSatisfy(slot ->
                    assertThat(slot.getVoto().name()).isEqualTo("APROVADO"));
        } finally {
            if (!TestTransaction.isActive()) {
                TestTransaction.start();
            }
            normaInternaRepository.deleteById(normaId);
            usuarioRepository.deleteById("NORM02");
            TestTransaction.flagForCommit();
            TestTransaction.end();
        }
    }
}
