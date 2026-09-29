package br.com.fastshop.gan.trocas.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.fastshop.gan.cadastros.GanCadastrosApplication;
import br.com.fastshop.gan.cadastros.domain.Empresa;
import br.com.fastshop.gan.cadastros.domain.EmpresaId;
import br.com.fastshop.gan.cadastros.domain.Usuario;
import br.com.fastshop.gan.cadastros.repository.EmpresaRepository;
import br.com.fastshop.gan.cadastros.repository.UsuarioRepository;
import br.com.fastshop.gan.cadastros.security.JwtService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Testes de comportamento de negócio (não de fronteira de transação — isso já está em
 * {@code TrocaControllerIT}) para o fluxo principal de {@code TrocaController}: abertura,
 * avaliação com aprovação automática, aprovação por alçada, e finalização.
 */
@SpringBootTest(classes = GanCadastrosApplication.class)
@AutoConfigureMockMvc
@Transactional
class TrocaControllerBehaviorIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private EmpresaRepository empresaRepository;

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

    private long abrirFicha(String token, int empresaCodigo, String nfNumero, String subtipo) throws Exception {
        Empresa empresa = new Empresa();
        empresa.setId(new EmpresaId(empresaCodigo, "14"));
        empresa.setNome("Filial para teste de comportamento " + empresaCodigo);
        empresaRepository.saveAndFlush(empresa);

        String corpo = """
                {"empresaCodigo":%d,"empresaFilial":"14","nfNumero":"%s","nfSerie":"01",
                 "nfFilial":"14","nfDataEmissao":"2026-05-01","nfDataExpedicao":"2026-05-02",
                 "nfDataEntrega":"2026-05-03","codigoCliente":"CLI0090","subtipo":"%s",
                 "notaFiscalFba":false}
                """.formatted(empresaCodigo, nfNumero, subtipo);
        String resposta = mockMvc.perform(post("/api/trocas")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpo))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(resposta).get("id").asLong();
    }

    @Test
    void abrirFichaComSucessoIniciaEmProcesso() throws Exception {
        String token = token("TROCAB01", "VENDEDOR");

        Empresa empresa = new Empresa();
        empresa.setId(new EmpresaId(20, "14"));
        empresa.setNome("Filial para abertura de ficha");
        empresaRepository.saveAndFlush(empresa);

        mockMvc.perform(post("/api/trocas")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"empresaCodigo":20,"empresaFilial":"14","nfNumero":"400001",
                                 "nfSerie":"01","nfFilial":"14","nfDataEmissao":"2026-05-01",
                                 "codigoCliente":"CLI0090","subtipo":"TROCA_NF_NAO_EXPEDIDA",
                                 "notaFiscalFba":false}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("EM_PROCESSO"))
                .andExpect(jsonPath("$.processoFinalizado").value(false));
    }

    @Test
    void avaliarDevolucaoNoAtoEntregaAprovaAutomaticamente() throws Exception {
        String token = token("TROCAB02", "VENDEDOR");
        long trocaId = abrirFicha(token, 21, "400002", "DEVOLUCAO_NO_ATO_ENTREGA");

        mockMvc.perform(post("/api/trocas/" + trocaId + "/avaliacao")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"isListaCasamento":false,"retiradoPorConvidados":false,
                                 "produtoNoEstadoSemDefeitoConfirmado":false,"trocaParcial":false,
                                 "nfMesmoDia":false,"linhaBranca":false,"notaTipoRu":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("LIBERADA"))
                .andExpect(jsonPath("$.aprovadoPor").value("DEVOLUCAO_NO_ATO"));
    }

    @Test
    void aprovarComGerenteDentroDaJanelaLiberaAFicha() throws Exception {
        String tokenVendedor = token("TROCAB03", "VENDEDOR");
        long trocaId = abrirFicha(tokenVendedor, 22, "400003", "TROCA_NF_NAO_EXPEDIDA");
        String tokenGerente = token("TROCAB04", "GERENTE");

        mockMvc.perform(post("/api/trocas/" + trocaId + "/aprovacao")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"grupoUsuario":"GERENTE","diasDesdeAberturaDaNf":5,
                                 "condicaoPagamentoRestrita":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("LIBERADA"))
                .andExpect(jsonPath("$.aprovadoPor").value("TROCAB04"));
    }

    @Test
    void aprovarForaDaJanelaDoGerenteSemSerSacRetorna422() throws Exception {
        String tokenVendedor = token("TROCAB05", "VENDEDOR");
        long trocaId = abrirFicha(tokenVendedor, 23, "400004", "TROCA_NF_NAO_EXPEDIDA");
        String tokenGerente = token("TROCAB06", "GERENTE");

        mockMvc.perform(post("/api/trocas/" + trocaId + "/aprovacao")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"grupoUsuario":"GERENTE","diasDesdeAberturaDaNf":45,
                                 "condicaoPagamentoRestrita":false}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void aprovarDuasVezesNaSegundaRetorna422() throws Exception {
        String tokenVendedor = token("TROCAB07", "VENDEDOR");
        long trocaId = abrirFicha(tokenVendedor, 24, "400005", "TROCA_NF_NAO_EXPEDIDA");
        String tokenGerente = token("TROCAB08", "GERENTE");

        String corpoAprovacao = """
                {"grupoUsuario":"GERENTE","diasDesdeAberturaDaNf":5,
                 "condicaoPagamentoRestrita":false}
                """;

        mockMvc.perform(post("/api/trocas/" + trocaId + "/aprovacao")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpoAprovacao))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/trocas/" + trocaId + "/aprovacao")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpoAprovacao))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void finalizarMarcaProcessoFinalizado() throws Exception {
        String token = token("TROCAB09", "VENDEDOR");
        long trocaId = abrirFicha(token, 25, "400006", "TROCA_NF_NAO_EXPEDIDA");

        mockMvc.perform(post("/api/trocas/" + trocaId + "/finalizar")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FINALIZADA"))
                .andExpect(jsonPath("$.processoFinalizado").value(true));
    }
}
