package br.com.fastshop.gan.comissoes.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.fastshop.gan.cadastros.GanCadastrosApplication;
import br.com.fastshop.gan.cadastros.domain.Usuario;
import br.com.fastshop.gan.cadastros.repository.UsuarioRepository;
import br.com.fastshop.gan.cadastros.security.JwtService;
import br.com.fastshop.gan.comissoes.domain.VigenciaComissaoMista;
import br.com.fastshop.gan.comissoes.repository.VigenciaComissaoMistaRepository;
import java.math.BigDecimal;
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
 * Testes de comportamento de negócio para {@code ComisProdController}, {@code ComissaoMistaController}
 * e {@code ReguaController} — os três controllers restantes do módulo Vendas/PDV/Comissões sem
 * nenhuma cobertura de {@code MockMvc}. A cascata completa de {@code ComisProdService} já tem
 * teste unitário dedicado ({@code ComisProdServiceTest}, com {@code ReguaService} mockado), então
 * aqui o foco é a integração HTTP real (request → régua em banco → resposta), não redecidir as 12
 * regras da cascata.
 *
 * <p><b>Cuidado ao adicionar novos casos que usem régua real</b>: {@code ReguaService} mantém um
 * cache em memória ({@code ConcurrentHashMap}, sem TTL por padrão) num bean singleton — esse cache
 * sobrevive ao rollback de `@Transactional` de cada método de teste (só é invalidado por escrita
 * via {@code gravar()} ou por TTL configurado) e é compartilhado por toda a execução da JVM de
 * teste, não só por esta classe. Por isso cada chave de régua usada aqui é exclusiva desta classe
 * e nunca reaproveitada com valores diferentes entre os testes.
 */
@SpringBootTest(classes = GanCadastrosApplication.class)
@AutoConfigureMockMvc
@Transactional
class ComissoesControllerIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private VigenciaComissaoMistaRepository vigenciaRepository;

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

    // ---- ComisProdController ----

    @Test
    void calcularComVendedorM1RetornaRegraM1SemPrecisarDeRegua() throws Exception {
        String token = token("COM01", "VENDEDOR");

        mockMvc.perform(post("/api/comissoes/servicos/calcular")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"codigoProduto":"SRV001","valor":1000.00,"dataVenda":"2026-06-01",
                                 "conjunto":false,"vendedorM1":true,"percentualM1":10,
                                 "vendedorComissaoMista":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.regra").value("M1"))
                .andExpect(jsonPath("$.percentual").value(10))
                .andExpect(jsonPath("$.valorComissao").value(100.00));
    }

    @Test
    void calcularComReguaSrvAutomacaoCadastradaAplicaOPercentualConfigurado() throws Exception {
        String token = token("COM02", "GERENTE");
        mockMvc.perform(put("/api/comissoes/reguas/_srv_automacao")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"valores":["AUTO"]}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/comissoes/servicos/calcular")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"codigoProduto":"AUTO123","valor":200.00,"dataVenda":"2026-06-01",
                                 "conjunto":false,"vendedorM1":false,"vendedorComissaoMista":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.regra").value("SRV_AUTOMACAO"))
                .andExpect(jsonPath("$.percentual").value(1.5));
    }

    @Test
    void calcularSemNenhumaReguaCadastradaParaSrvAutomacaoRetorna422() throws Exception {
        String token = token("COM03", "VENDEDOR");

        mockMvc.perform(post("/api/comissoes/servicos/calcular")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"codigoProduto":"XYZ999","valor":200.00,"dataVenda":"2026-06-01",
                                 "conjunto":false,"vendedorM1":false,"vendedorComissaoMista":false}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    // ---- ComissaoMistaController ----

    @Test
    void cicloComDiaAntesDoVinteQuatroPertenceAoCicloDoMesAnterior() throws Exception {
        String token = token("COM04", "VENDEDOR");

        mockMvc.perform(get("/api/comissoes/mista/ciclo")
                        .header("Authorization", "Bearer " + token)
                        .param("data", "2026-06-10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.inicio").value("2026-05-24"))
                .andExpect(jsonPath("$.fim").value("2026-06-23"));
    }

    @Test
    void cicloComDiaAPartirDoVinteQuatroPertenceAoCicloDoProprioMes() throws Exception {
        String token = token("COM05", "VENDEDOR");

        mockMvc.perform(get("/api/comissoes/mista/ciclo")
                        .header("Authorization", "Bearer " + token)
                        .param("data", "2026-06-24"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.inicio").value("2026-06-24"))
                .andExpect(jsonPath("$.fim").value("2026-07-23"));
    }

    private void criarVigencia(LocalDate inicio, LocalDate fim) {
        VigenciaComissaoMista vigencia = new VigenciaComissaoMista();
        vigencia.setDataInicio(inicio);
        vigencia.setDataFim(fim);
        vigencia.setPercentualAcessorio(new BigDecimal("2.00"));
        vigencia.setPercentualProduto(new BigDecimal("1.50"));
        vigencia.setPercentualServico(new BigDecimal("3.00"));
        vigencia.setPercentualHabilitacao(new BigDecimal("5.00"));
        vigencia.setPercentualExcedenteTeto(new BigDecimal("4.00"));
        vigenciaRepository.saveAndFlush(vigencia);
    }

    @Test
    void percentualPorCategoriaComVigenciaCadastradaRetornaOValorDaCategoria() throws Exception {
        String token = token("COM06", "VENDEDOR");
        criarVigencia(LocalDate.of(2026, 1, 1), null);

        mockMvc.perform(get("/api/comissoes/mista/percentual")
                        .header("Authorization", "Bearer " + token)
                        .param("categoria", "SERVICO")
                        .param("data", "2026-06-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").value(3.00));
    }

    @Test
    void percentualSemVigenciaCadastradaRetorna422() throws Exception {
        String token = token("COM07", "VENDEDOR");

        mockMvc.perform(get("/api/comissoes/mista/percentual")
                        .header("Authorization", "Bearer " + token)
                        .param("categoria", "PRODUTO")
                        .param("data", "2019-01-01"))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void acrescimoTetoComFaturamentoAcimaDoTetoCalculaOExcedente() throws Exception {
        String token = token("COM08", "VENDEDOR");
        criarVigencia(LocalDate.of(2026, 1, 1), null);

        mockMvc.perform(post("/api/comissoes/mista/acrescimo-teto")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"faturamentoCiclo":15000.00,"teto":10000.00,"data":"2026-06-01"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").value(200.00));
    }

    @Test
    void acrescimoTetoComFaturamentoDentroDoTetoRetornaZero() throws Exception {
        String token = token("COM09", "VENDEDOR");
        criarVigencia(LocalDate.of(2026, 1, 1), null);

        mockMvc.perform(post("/api/comissoes/mista/acrescimo-teto")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"faturamentoCiclo":8000.00,"teto":10000.00,"data":"2026-06-01"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").value(0));
    }

    // ---- ReguaController ----

    @Test
    void consultarReguaCadastradaRetornaValoresEConcatenado() throws Exception {
        String token = token("COM10", "GERENTE");
        mockMvc.perform(put("/api/comissoes/reguas/TST_RG_CONSULTAR")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"valores":["AA","BB"]}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/comissoes/reguas/TST_RG_CONSULTAR")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valores[0]").value("AA"))
                .andExpect(jsonPath("$.valores[1]").value("BB"))
                .andExpect(jsonPath("$.concatenado").value("AA_BB"));
    }

    @Test
    void consultarReguaNaoCadastradaRetorna422() throws Exception {
        String token = token("COM11", "VENDEDOR");

        mockMvc.perform(get("/api/comissoes/reguas/TST_RG_INEXIST")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void gravarSubstituiTodosOsValoresAnterioresEPersisteDeVerdade() throws Exception {
        String token = token("COM12", "GERENTE");
        mockMvc.perform(put("/api/comissoes/reguas/TST_RG_GRAVAR")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"valores":["V1","V2","V3"]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valores.length()").value(3));

        mockMvc.perform(put("/api/comissoes/reguas/TST_RG_GRAVAR")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"valores":["NOVO"]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valores.length()").value(1))
                .andExpect(jsonPath("$.valores[0]").value("NOVO"));
    }

    @Test
    void gravarComListaVaziaRetorna400() throws Exception {
        String token = token("COM13", "GERENTE");

        mockMvc.perform(put("/api/comissoes/reguas/TST_RG_VAZIA")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"valores":[]}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void gravarSemPapelDeGerenteRetorna403() throws Exception {
        String token = token("COM14", "VENDEDOR");

        mockMvc.perform(put("/api/comissoes/reguas/TST_RG_SEMPERM")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"valores":["X"]}
                                """))
                .andExpect(status().isForbidden());
    }
}
