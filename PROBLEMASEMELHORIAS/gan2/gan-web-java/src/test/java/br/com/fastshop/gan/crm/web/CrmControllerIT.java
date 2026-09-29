package br.com.fastshop.gan.crm.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.fastshop.gan.cadastros.GanCadastrosApplication;
import br.com.fastshop.gan.cadastros.domain.Usuario;
import br.com.fastshop.gan.cadastros.repository.UsuarioRepository;
import br.com.fastshop.gan.cadastros.security.JwtService;
import br.com.fastshop.gan.crm.domain.CampanhaGarantia;
import br.com.fastshop.gan.crm.domain.StatusCampanhaGarantia;
import br.com.fastshop.gan.crm.repository.CampanhaGarantiaRepository;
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
 * Testes de comportamento de negócio para {@code CampanhaGarantiaController} e
 * {@code FiltroExtracaoController} — {@code CampanhaGarantia} não tem nenhuma associação, e
 * {@code FiltroExtracaoController} nem toca o banco (o motor de decisão recebe tudo já resolvido
 * no request), então não há risco do padrão de entidade desanexada; foco em regra de negócio, sem
 * {@code TestTransaction}.
 *
 * <p>Os casos de {@code FiltroExtracaoController} servem também de teste de regressão para 3 dos
 * bugs estruturais que a Fase 2 encontrou e esta reescrita corrigiu por desenho (ver Javadoc de
 * {@code FiltroExtracaoService}): canal {@code AUTOMACAO} selecionável, lógica não invertida do
 * filtro "Pesquisas Anteriores"/{@code LISTAR}, e motivo de descarte sempre preenchido.
 */
@SpringBootTest(classes = GanCadastrosApplication.class)
@AutoConfigureMockMvc
@Transactional
class CrmControllerIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private CampanhaGarantiaRepository campanhaGarantiaRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private String token(String codigo) {
        Usuario usuario = new Usuario();
        usuario.setCodigo(codigo);
        usuario.setNomeReal("Usuário " + codigo);
        usuario.setSenhaHash(passwordEncoder.encode("Senha@123"));
        usuario.setGrupo("GERENTE");
        usuario.setFilial("14");
        usuario.setDesligado(false);
        usuarioRepository.saveAndFlush(usuario);
        return jwtService.gerarToken(codigo);
    }

    // ---- CampanhaGarantiaController ----

    @Test
    void registrarComVendaEfetivadaENotaVmPersisteDeVerdadeComEnvioZerado() throws Exception {
        String token = token("CRM01");

        String resposta = mockMvc.perform(post("/api/crm/campanhas-garantia")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"certificado":"CERT001","codigoCliente":"CLI001","tipoPlano":"GARANTIA_ESTENDIDA",
                                 "dataInicio":"2026-01-01","dataTermino":"2027-01-01",
                                 "status":"VENDA_EFETIVADA","marca":"Samsung","modelo":"TV55",
                                 "notaFiscal":"VM"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.certificado").value("CERT001"))
                .andExpect(jsonPath("$.dataHoraEnvio").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        long id = objectMapper.readTree(resposta).get("id").asLong();

        CampanhaGarantia relida = campanhaGarantiaRepository.findById(id).orElseThrow();
        assertThat(relida.getDataHoraEnvio()).isNull();
        assertThat(relida.getStatus()).isEqualTo(StatusCampanhaGarantia.VENDA_EFETIVADA);
    }

    @Test
    void registrarComVendaSemNotaTambemEhElegivel() throws Exception {
        String token = token("CRM02");

        mockMvc.perform(post("/api/crm/campanhas-garantia")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"certificado":"CERT002","codigoCliente":"CLI002",
                                 "dataInicio":"2026-01-01","dataTermino":"2027-01-01",
                                 "status":"VENDA_EFETIVADA","notaFiscal":"999999"}
                                """))
                .andExpect(status().isOk());
    }

    @Test
    void registrarComStatusDiferenteDeVendaEfetivadaRetorna422() throws Exception {
        String token = token("CRM03");

        mockMvc.perform(post("/api/crm/campanhas-garantia")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"certificado":"CERT003","codigoCliente":"CLI003",
                                 "dataInicio":"2026-01-01","dataTermino":"2027-01-01",
                                 "status":"VENDA_FUTURA","notaFiscal":"VM"}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void registrarComNotaForaDoTipoElegivelRetorna422() throws Exception {
        String token = token("CRM04");

        mockMvc.perform(post("/api/crm/campanhas-garantia")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"certificado":"CERT004","codigoCliente":"CLI004",
                                 "dataInicio":"2026-01-01","dataTermino":"2027-01-01",
                                 "status":"VENDA_EFETIVADA","notaFiscal":"VF"}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void buscarPorCertificadoRetornaTodosOsRegistrosDaqueleCertificado() throws Exception {
        String token = token("CRM05");
        CampanhaGarantia c1 = novaCampanha("CERT005", StatusCampanhaGarantia.VENDA_EFETIVADA);
        campanhaGarantiaRepository.saveAndFlush(c1);
        CampanhaGarantia c2 = novaCampanha("CERT005", StatusCampanhaGarantia.DEVOLUCAO_CANCELAMENTO);
        campanhaGarantiaRepository.saveAndFlush(c2);
        CampanhaGarantia outroCertificado = novaCampanha("CERT999", StatusCampanhaGarantia.VENDA_EFETIVADA);
        campanhaGarantiaRepository.saveAndFlush(outroCertificado);

        mockMvc.perform(get("/api/crm/campanhas-garantia/certificado/CERT005")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void expirarVigenciaMarcaVencidasComoDevolucaoCancelamentoEPersisteDeVerdade() throws Exception {
        String token = token("CRM06");
        CampanhaGarantia vencida = novaCampanha("CERT006", StatusCampanhaGarantia.VENDA_EFETIVADA);
        vencida.setDataTermino(LocalDate.of(2026, 1, 1));
        long idVencida = campanhaGarantiaRepository.saveAndFlush(vencida).getId();
        CampanhaGarantia aindaVigente = novaCampanha("CERT007", StatusCampanhaGarantia.VENDA_EFETIVADA);
        aindaVigente.setDataTermino(LocalDate.of(2027, 1, 1));
        long idVigente = campanhaGarantiaRepository.saveAndFlush(aindaVigente).getId();

        mockMvc.perform(post("/api/crm/campanhas-garantia/expirar-vigencia")
                        .header("Authorization", "Bearer " + token)
                        .param("hoje", "2026-06-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].certificado").value("CERT006"));

        CampanhaGarantia relidaVencida = campanhaGarantiaRepository.findById(idVencida).orElseThrow();
        assertThat(relidaVencida.getStatus()).isEqualTo(StatusCampanhaGarantia.DEVOLUCAO_CANCELAMENTO);
        CampanhaGarantia relidaVigente = campanhaGarantiaRepository.findById(idVigente).orElseThrow();
        assertThat(relidaVigente.getStatus()).isEqualTo(StatusCampanhaGarantia.VENDA_EFETIVADA);
    }

    private CampanhaGarantia novaCampanha(String certificado, StatusCampanhaGarantia status) {
        CampanhaGarantia campanha = new CampanhaGarantia();
        campanha.setCertificado(certificado);
        campanha.setCodigoCliente("CLI-" + certificado);
        campanha.setDataInicio(LocalDate.of(2026, 1, 1));
        campanha.setDataTermino(LocalDate.of(2027, 1, 1));
        campanha.setStatus(status);
        return campanha;
    }

    // ---- FiltroExtracaoController ----

    @Test
    void avaliarComCanalNaoSelecionadoDescarta() throws Exception {
        String token = token("CRM07");

        mockMvc.perform(post("/api/crm/extracao/avaliar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"canaisSelecionados":["LOJA"],"considerarVendaFutura":true,
                                 "pesquisasAnteriores":[],"canalVendaDoRegistro":"SITE",
                                 "vendaFutura":false,"datasRecebimentoPesquisasAnteriores":{}}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incluir").value(false))
                .andExpect(jsonPath("$.motivoDescarte").isNotEmpty());
    }

    @Test
    void avaliarComCanalAutomacaoSelecionadoIncluiRegressaoDoBug1() throws Exception {
        String token = token("CRM08");

        mockMvc.perform(post("/api/crm/extracao/avaliar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"canaisSelecionados":["AUTOMACAO"],"considerarVendaFutura":true,
                                 "pesquisasAnteriores":[],"canalVendaDoRegistro":"AUTOMACAO",
                                 "vendaFutura":false,"datasRecebimentoPesquisasAnteriores":{}}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incluir").value(true));
    }

    @Test
    void avaliarComVendaFuturaNaoConsideradaDescarta() throws Exception {
        String token = token("CRM09");

        mockMvc.perform(post("/api/crm/extracao/avaliar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"canaisSelecionados":["LOJA"],"considerarVendaFutura":false,
                                 "pesquisasAnteriores":[],"canalVendaDoRegistro":"LOJA",
                                 "vendaFutura":true,"datasRecebimentoPesquisasAnteriores":{}}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incluir").value(false))
                .andExpect(jsonPath("$.motivoDescarte", org.hamcrest.Matchers.containsString("FVF")));
    }

    @Test
    void avaliarComPesquisaNaoListarDentroDoPeriodoDescarta() throws Exception {
        String token = token("CRM10");

        mockMvc.perform(post("/api/crm/extracao/avaliar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"canaisSelecionados":["LOJA"],"considerarVendaFutura":true,
                                 "pesquisasAnteriores":[{"idPesquisa":"P1","acao":"NAO_LISTAR",
                                                          "periodoInicio":"2026-01-01","periodoFim":"2026-12-31"}],
                                 "canalVendaDoRegistro":"LOJA","vendaFutura":false,
                                 "datasRecebimentoPesquisasAnteriores":{"P1":"2026-06-01"}}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incluir").value(false))
                .andExpect(jsonPath("$.motivoDescarte", org.hamcrest.Matchers.containsString("regra N")));
    }

    @Test
    void avaliarComPesquisaListarForaDoPeriodoDescartaRegressaoDoBug2() throws Exception {
        String token = token("CRM11");

        mockMvc.perform(post("/api/crm/extracao/avaliar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"canaisSelecionados":["LOJA"],"considerarVendaFutura":true,
                                 "pesquisasAnteriores":[{"idPesquisa":"P2","acao":"LISTAR",
                                                          "periodoInicio":"2026-01-01","periodoFim":"2026-12-31"}],
                                 "canalVendaDoRegistro":"LOJA","vendaFutura":false,
                                 "datasRecebimentoPesquisasAnteriores":{}}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incluir").value(false))
                .andExpect(jsonPath("$.motivoDescarte", org.hamcrest.Matchers.containsString("regra S")));
    }

    @Test
    void avaliarComPesquisaListarDentroDoPeriodoInclui() throws Exception {
        String token = token("CRM12");

        mockMvc.perform(post("/api/crm/extracao/avaliar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"canaisSelecionados":["LOJA"],"considerarVendaFutura":true,
                                 "pesquisasAnteriores":[{"idPesquisa":"P3","acao":"LISTAR",
                                                          "periodoInicio":"2026-01-01","periodoFim":"2026-12-31"}],
                                 "canalVendaDoRegistro":"LOJA","vendaFutura":false,
                                 "datasRecebimentoPesquisasAnteriores":{"P3":"2026-06-01"}}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incluir").value(true));
    }

    @Test
    void avaliarSemFiltrosDePesquisaAnteriorInclui() throws Exception {
        String token = token("CRM13");

        mockMvc.perform(post("/api/crm/extracao/avaliar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"canaisSelecionados":["LOJA","SITE"],"considerarVendaFutura":false,
                                 "pesquisasAnteriores":[],"canalVendaDoRegistro":"SITE",
                                 "vendaFutura":false,"datasRecebimentoPesquisasAnteriores":{}}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incluir").value(true));
    }
}
