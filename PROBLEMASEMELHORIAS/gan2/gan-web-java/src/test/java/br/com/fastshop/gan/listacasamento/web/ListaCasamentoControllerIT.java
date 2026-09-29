package br.com.fastshop.gan.listacasamento.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.fastshop.gan.cadastros.GanCadastrosApplication;
import br.com.fastshop.gan.cadastros.domain.Usuario;
import br.com.fastshop.gan.cadastros.repository.UsuarioRepository;
import br.com.fastshop.gan.cadastros.security.JwtService;
import br.com.fastshop.gan.listacasamento.domain.ItemListaCasamento;
import br.com.fastshop.gan.listacasamento.domain.ListaCasamento;
import br.com.fastshop.gan.listacasamento.repository.ItemListaCasamentoRepository;
import br.com.fastshop.gan.listacasamento.repository.ListaCasamentoRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Testes de comportamento de negócio para {@code ListaCasamentoController} e
 * {@code ItemListaCasamentoController} — módulo confirmado limpo quanto ao padrão de bug de
 * entidade desanexada: {@code AutorizacaoFaturamentoService}/{@code EfetivacaoAfService} nunca
 * acessam a associação lazy {@code ItemListaCasamento#lista} (só {@code RegistroStatusAfController}
 * o faz, e apenas via {@code .getId()}, seguro pela otimização de proxy do Hibernate). Por isso
 * este teste foca em regra de negócio (validações de cadastro/AF/devolução), não na fronteira de
 * transação — não precisa de {@code TestTransaction}.
 */
@SpringBootTest(classes = GanCadastrosApplication.class)
@AutoConfigureMockMvc
@Transactional
class ListaCasamentoControllerIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private ListaCasamentoRepository listaCasamentoRepository;

    @Autowired
    private ItemListaCasamentoRepository itemListaCasamentoRepository;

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

    private long criarItem(String codigoProduto) {
        ListaCasamento lista = new ListaCasamento();
        lista.setCodigoNoivo("CPF_NOIVO_" + codigoProduto);
        lista.setCodigoNoiva("CPF_NOIVA_" + codigoProduto);
        lista.setDataCasamento(LocalDate.now().plusDays(30));
        lista.setDataEncerramento(LocalDate.now().plusDays(40));
        listaCasamentoRepository.saveAndFlush(lista);

        ItemListaCasamento item = new ItemListaCasamento();
        item.setLista(lista);
        item.setCodigoProduto(codigoProduto);
        return itemListaCasamentoRepository.saveAndFlush(item).getId();
    }

    // ---- ListaCasamentoController ----

    @Test
    void validarCadastroComSucessoRetornaDataDeEncerramento() throws Exception {
        String token = token("LST01");

        mockMvc.perform(post("/api/lista-casamento/validar-cadastro")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cpfNoivo":"11111111111","cpfNoiva":"22222222222",
                                 "cpfNoivoJaTemListaAberta":false,"cpfNoivaJaTemListaAberta":false,
                                 "dataCasamento":"2026-12-25","diasLimite":365}
                                """))
                .andExpect(status().isOk())
                .andExpect(content().string("\"2027-01-04\""));
    }

    @Test
    void validarCadastroComCpfsIguaisRetorna422() throws Exception {
        String token = token("LST02");

        mockMvc.perform(post("/api/lista-casamento/validar-cadastro")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cpfNoivo":"11111111111","cpfNoiva":"11111111111",
                                 "cpfNoivoJaTemListaAberta":false,"cpfNoivaJaTemListaAberta":false,
                                 "dataCasamento":"2026-12-25","diasLimite":365}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void validarCadastroComNoivaJaTendoListaAbertaRetorna422() throws Exception {
        String token = token("LST03");

        mockMvc.perform(post("/api/lista-casamento/validar-cadastro")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cpfNoivo":"11111111111","cpfNoiva":"22222222222",
                                 "cpfNoivoJaTemListaAberta":false,"cpfNoivaJaTemListaAberta":true,
                                 "dataCasamento":"2026-12-25","diasLimite":365}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void validarCadastroComDataAlemDoLimiteRetorna422() throws Exception {
        String token = token("LST04");

        mockMvc.perform(post("/api/lista-casamento/validar-cadastro")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cpfNoivo":"11111111111","cpfNoiva":"22222222222",
                                 "cpfNoivoJaTemListaAberta":false,"cpfNoivaJaTemListaAberta":false,
                                 "dataCasamento":"2028-12-25","diasLimite":365}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    // ---- ItemListaCasamentoController ----

    @Test
    void validarAfDeItemLivreRetornaLivreSemConfirmacao() throws Exception {
        String token = token("LST05");
        long itemId = criarItem("PROD001");

        mockMvc.perform(post("/api/lista-casamento/itens/" + itemId + "/validar-af")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.livre").value(true))
                .andExpect(jsonPath("$.requerConfirmacaoDeSubstituicao").value(false));
    }

    @Test
    void validarAfDeItemJaRetiradoRetorna422() throws Exception {
        String token = token("LST06");
        long itemId = criarItem("PROD002");
        ItemListaCasamento item = itemListaCasamentoRepository.findById(itemId).orElseThrow();
        item.setNotaFiscalRemessa(900001L);
        itemListaCasamentoRepository.saveAndFlush(item);

        mockMvc.perform(post("/api/lista-casamento/itens/" + itemId + "/validar-af")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void efetivarAfComSucessoPersisteDeVerdade() throws Exception {
        String token = token("LST07");
        long itemId = criarItem("PROD003");

        mockMvc.perform(post("/api/lista-casamento/itens/" + itemId + "/efetivar-af")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"numeroAf":123456,"disponibilidadeEntregaInstala":true,
                                 "disponibilidadePack":true,"produtoForaDeLinha":false,
                                 "origem":"L","dataEntrega":"2026-11-01"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.af").value(123456))
                .andExpect(jsonPath("$.autorizacaoEfetivada").value(true));

        ItemListaCasamento relido = itemListaCasamentoRepository.findById(itemId).orElseThrow();
        org.assertj.core.api.Assertions.assertThat(relido.getAf()).isEqualTo(123456L);
        org.assertj.core.api.Assertions.assertThat(relido.isAvulso()).isTrue();
    }

    @Test
    void efetivarAfSemPackEComProdutoForaDeLinhaRetorna422ComMensagemEspecifica() throws Exception {
        String token = token("LST08");
        long itemId = criarItem("PROD004");

        mockMvc.perform(post("/api/lista-casamento/itens/" + itemId + "/efetivar-af")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"numeroAf":123457,"disponibilidadeEntregaInstala":true,
                                 "disponibilidadePack":false,"produtoForaDeLinha":true,
                                 "origem":"L","dataEntrega":"2026-11-01"}
                                """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.mensagem", org.hamcrest.Matchers.containsString("fora de linha")));
    }

    @Test
    void cancelarAfPelosNoivosLimpaAfEDesfazAutorizacao() throws Exception {
        String token = token("LST09");
        long itemId = criarItem("PROD005");
        ItemListaCasamento item = itemListaCasamentoRepository.findById(itemId).orElseThrow();
        item.setAf(555L);
        item.setAutorizacaoEfetivada(true);
        itemListaCasamentoRepository.saveAndFlush(item);

        mockMvc.perform(post("/api/lista-casamento/itens/" + itemId + "/cancelar-af-pelos-noivos")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.af").doesNotExist())
                .andExpect(jsonPath("$.autorizacaoEfetivada").value(false));

        ItemListaCasamento relido = itemListaCasamentoRepository.findById(itemId).orElseThrow();
        org.assertj.core.api.Assertions.assertThat(relido.getAf()).isNull();
    }

    @Test
    void validarDevolucaoComFilialDesativadaRetorna422() throws Exception {
        String token = token("LST10");
        long itemId = criarItem("PROD006");

        mockMvc.perform(post("/api/lista-casamento/itens/" + itemId + "/validar-devolucao")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"filialDesativada":true,"nfAprovadaSefazOuContingencia":true}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void validarDevolucaoComNfNaoAprovadaRetorna422() throws Exception {
        String token = token("LST11");
        long itemId = criarItem("PROD007");

        mockMvc.perform(post("/api/lista-casamento/itens/" + itemId + "/validar-devolucao")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"filialDesativada":false,"nfAprovadaSefazOuContingencia":false}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void validarDevolucaoComTudoOkRetornaOk() throws Exception {
        String token = token("LST12");
        long itemId = criarItem("PROD008");

        mockMvc.perform(post("/api/lista-casamento/itens/" + itemId + "/validar-devolucao")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"filialDesativada":false,"nfAprovadaSefazOuContingencia":true}
                                """))
                .andExpect(status().isOk());
    }

    @Test
    void validarAfDeItemInexistenteRetorna422() throws Exception {
        String token = token("LST13");

        mockMvc.perform(post("/api/lista-casamento/itens/999999/validar-af")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnprocessableEntity());
    }
}
