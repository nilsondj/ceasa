package br.com.fastshop.gan.fiscalsaida.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.fastshop.gan.cadastros.GanCadastrosApplication;
import br.com.fastshop.gan.cadastros.domain.Usuario;
import br.com.fastshop.gan.cadastros.repository.UsuarioRepository;
import br.com.fastshop.gan.cadastros.security.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Teste de comportamento de negócio para {@code FiscalSaidaController} — fecha, junto com
 * {@code OcorrenciaArquivoFreteControllerIT}, os 47 controllers do projeto com cobertura de
 * comportamento.
 *
 * <p>Ambos os endpoints são cálculo puro sem persistência ({@code DecisaoCanalEmissaoService} e
 * {@code IsContribuinteService} já têm teste unitário dedicado com todas as combinações de regra
 * de negócio) — os casos aqui cobrem só o wiring HTTP: autenticação/autorização, deserialização
 * do request, serialização do response e o erro de negócio (limite de valor excedido) traduzido em
 * HTTP 422 pelo handler global.
 */
@SpringBootTest(classes = GanCadastrosApplication.class)
@AutoConfigureMockMvc
@Transactional
class FiscalSaidaControllerIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UsuarioRepository usuarioRepository;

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
    void decidirCanalParaPessoaJuridicaRetornaNfeCompleta() throws Exception {
        String token = token("FIS01", "GERENTE");

        mockMvc.perform(post("/api/fiscal-saida/decidir-canal")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tipoPessoa":"JURIDICA","filialTemNfce":true,"filialTemSat":false,
                                "filialTemMfe":false,"filialTemEcfLegado":false,"mfeEmContingencia":false,
                                "filialCdComBalcao":false,"contribuinte":true,"pafForcado":false,
                                "filialUltraFastSemPdvFiscal":false,"filialEcommerce":false,
                                "condicaoPagamentoVlOuBb":false,"filialCdComEntregaFutura":false,
                                "celularPosPagoVinculado":false,"cpfCnpjIdentificado":false,
                                "filialSaoPaulo":false,"valorVenda":500.00}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canal").value("NFE_COMPLETA"))
                .andExpect(jsonPath("$.motivoNfeCompletaForcada").value("Cliente Pessoa Juridica emite nota direto"));
    }

    @Test
    void decidirCanalParaPessoaFisicaComNfceAtivaRetornaCupomNfce() throws Exception {
        String token = token("FIS02", "GERENTE");

        mockMvc.perform(post("/api/fiscal-saida/decidir-canal")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tipoPessoa":"FISICA","filialTemNfce":true,"filialTemSat":false,
                                "filialTemMfe":false,"filialTemEcfLegado":false,"mfeEmContingencia":false,
                                "filialCdComBalcao":false,"contribuinte":true,"pafForcado":false,
                                "filialUltraFastSemPdvFiscal":false,"filialEcommerce":false,
                                "condicaoPagamentoVlOuBb":false,"filialCdComEntregaFutura":false,
                                "celularPosPagoVinculado":false,"cpfCnpjIdentificado":false,
                                "filialSaoPaulo":false,"valorVenda":500.00}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canal").value("NFCE"))
                .andExpect(jsonPath("$.motivoNfeCompletaForcada").doesNotExist());
    }

    @Test
    void decidirCanalComValorAcimaDoLimiteNfceSemIdentificacaoRetorna422() throws Exception {
        String token = token("FIS03", "GERENTE");

        mockMvc.perform(post("/api/fiscal-saida/decidir-canal")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tipoPessoa":"FISICA","filialTemNfce":true,"filialTemSat":false,
                                "filialTemMfe":false,"filialTemEcfLegado":false,"mfeEmContingencia":false,
                                "filialCdComBalcao":false,"contribuinte":true,"pafForcado":false,
                                "filialUltraFastSemPdvFiscal":false,"filialEcommerce":false,
                                "condicaoPagamentoVlOuBb":false,"filialCdComEntregaFutura":false,
                                "celularPosPagoVinculado":false,"cpfCnpjIdentificado":false,
                                "filialSaoPaulo":false,"valorVenda":15000.00}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void decidirCanalSemTipoPessoaRetorna400() throws Exception {
        String token = token("FIS04", "GERENTE");

        mockMvc.perform(post("/api/fiscal-saida/decidir-canal")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"filialTemNfce":true,"valorVenda":500.00}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void decidirCanalComUsuarioSemPermissaoRetorna403() throws Exception {
        String token = token("FIS05", "VENDEDOR");

        mockMvc.perform(post("/api/fiscal-saida/decidir-canal")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tipoPessoa":"JURIDICA","filialTemNfce":true,"valorVenda":500.00}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void verificarContribuintePessoaJuridicaNaoIsentaRetornaTrue() throws Exception {
        String token = token("FIS06", "ADMIN");

        mockMvc.perform(post("/api/fiscal-saida/verificar-contribuinte")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tipoPessoa":"JURIDICA","inscricaoEstadual":null,"isento":false,
                                "modoPaf":false,"operadorLogistico":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(content().string("true"));
    }

    @Test
    void verificarContribuintePessoaFisicaRetornaFalse() throws Exception {
        String token = token("FIS07", "ADMIN");

        mockMvc.perform(post("/api/fiscal-saida/verificar-contribuinte")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tipoPessoa":"FISICA","inscricaoEstadual":null,"isento":false,
                                "modoPaf":false,"operadorLogistico":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(content().string("false"));
    }

    @Test
    void verificarContribuinteOperadorLogisticoForcaTrueMesmoPjIsento() throws Exception {
        String token = token("FIS08", "ADMIN");

        mockMvc.perform(post("/api/fiscal-saida/verificar-contribuinte")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tipoPessoa":"JURIDICA","inscricaoEstadual":null,"isento":true,
                                "modoPaf":false,"operadorLogistico":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(content().string("true"));
    }
}
