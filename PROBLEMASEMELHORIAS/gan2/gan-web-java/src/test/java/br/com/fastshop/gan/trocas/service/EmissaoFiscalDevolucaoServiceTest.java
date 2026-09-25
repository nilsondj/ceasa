package br.com.fastshop.gan.trocas.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.cadastros.domain.Empresa;
import br.com.fastshop.gan.cadastros.domain.EmpresaId;
import br.com.fastshop.gan.cadastros.domain.TipoPessoa;
import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.fiscalentrada.domain.NotaFiscalEntrada;
import br.com.fastshop.gan.fiscalentrada.repository.NotaFiscalEntradaRepository;
import br.com.fastshop.gan.fiscalsaida.domain.TipoDocumentoFiscal;
import br.com.fastshop.gan.fiscalsaida.service.IsContribuinteService;
import br.com.fastshop.gan.parametros.domain.TipoDocumentoId;
import br.com.fastshop.gan.parametros.service.GeradorIdService;
import br.com.fastshop.gan.trocas.domain.Troca;
import br.com.fastshop.gan.trocas.repository.TrocaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida a orquestração de emissão de NF Série 2 de devolução a partir de uma ficha de Trocas. */
class EmissaoFiscalDevolucaoServiceTest {

    private GeradorIdService geradorIdService;
    private NotaFiscalEntradaRepository notaFiscalEntradaRepository;
    private TrocaRepository trocaRepository;
    private EmissaoFiscalDevolucaoService service;

    @BeforeEach
    void setUp() {
        geradorIdService = mock(GeradorIdService.class);
        notaFiscalEntradaRepository = mock(NotaFiscalEntradaRepository.class);
        trocaRepository = mock(TrocaRepository.class);
        service = new EmissaoFiscalDevolucaoService(
                new RotaDevolucaoFiscalService(new IsContribuinteService()),
                new MapeamentoTipoDocumentoDevolucaoService(),
                new PreCondicaoEmissaoNfs2Service(),
                geradorIdService,
                notaFiscalEntradaRepository,
                trocaRepository);

        when(geradorIdService.gerarProximoId(eq(TipoDocumentoId.DOCINT), any(), any())).thenReturn(4242L);
        when(notaFiscalEntradaRepository.save(any())).thenAnswer(inv -> {
            NotaFiscalEntrada nota = inv.getArgument(0);
            nota.setId(99L);
            return nota;
        });
        when(trocaRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private Troca trocaComOrigem(TipoDocumentoFiscal tipoOrigem) {
        Empresa empresa = new Empresa();
        empresa.setId(new EmpresaId(1, "14"));

        Troca troca = new Troca();
        troca.setEmpresa(empresa);
        troca.setNfOrigemNumero("123456");
        troca.setNfOrigemSerie("01");
        troca.setNfOrigemFilial("14");
        troca.setCodigoCliente("CLI0001");
        troca.setTipoDocumentoOrigem(tipoOrigem);
        return troca;
    }

    @Test
    void clientePjContribuinteLancaExcecaoDeRotaNaoImplementada() {
        Troca troca = trocaComOrigem(TipoDocumentoFiscal.VM);

        assertThatThrownBy(() -> service.emitirNfS2(
                troca, TipoPessoa.JURIDICA, "123456", false, false, false, true, true))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("entradaPJ");
    }

    @Test
    void tipoDeOrigemSemMapeamentoConfirmadoBloqueia() {
        Troca troca = trocaComOrigem(TipoDocumentoFiscal.VN);

        assertThatThrownBy(() -> service.emitirNfS2(
                troca, TipoPessoa.FISICA, null, false, false, false, true, true))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("Tipo de NF nao previsto para devolucao");
    }

    @Test
    void semPrecondicaoSatisfeitaBloqueiaMesmoComTipoMapeado() {
        Troca troca = trocaComOrigem(TipoDocumentoFiscal.VM);

        assertThatThrownBy(() -> service.emitirNfS2(
                troca, TipoPessoa.FISICA, null, false, false, false, false, true))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("ORM/validacao SEFAZ");
    }

    @Test
    void emiteNotaFiscalEntradaEVinculaNaTrocaQuandoTudoResolvido() {
        Troca troca = trocaComOrigem(TipoDocumentoFiscal.VM);

        NotaFiscalEntrada nota = service.emitirNfS2(
                troca, TipoPessoa.FISICA, null, false, false, false, true, true);

        assertThat(nota.getEmpresa()).isEqualTo(1);
        assertThat(nota.getFilial()).isEqualTo("14");
        assertThat(nota.getDocumentoInterno()).isEqualTo(4242L);
        assertThat(nota.getDocumentoFaturamento()).isEqualTo(123456L);
        assertThat(nota.isEmitidaInternamente()).isTrue();
        assertThat(troca.getNotaFiscalEntradaId()).isEqualTo(99L);
    }

    @Test
    void origemR5MapeiaParaD5NaEmissao() {
        Troca troca = trocaComOrigem(TipoDocumentoFiscal.R5);

        NotaFiscalEntrada nota = service.emitirNfS2(
                troca, TipoPessoa.FISICA, null, false, false, false, true, true);

        assertThat(nota.getTipoDocumento().name()).isEqualTo("D5");
    }
}
