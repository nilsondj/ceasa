package br.com.fastshop.gan.parametros.celular.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.diversos.celular.domain.OperadoraCelular;
import br.com.fastshop.gan.diversos.celular.repository.OperadoraCelularRepository;
import br.com.fastshop.gan.parametros.celular.domain.LinhaImportacaoPreco;
import br.com.fastshop.gan.parametros.celular.domain.PlanoCelular;
import br.com.fastshop.gan.parametros.celular.domain.PrecoCelular;
import br.com.fastshop.gan.parametros.celular.repository.PlanoCelularRepository;
import br.com.fastshop.gan.parametros.celular.repository.PrecoCelularRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida a importação "tudo ou nada" de preços de celular e a geração de CCODPLA em registros novos. */
class ImportacaoPrecoCelularServiceTest {

    private static final VerificadorReferenciasExternasPreco VERIFICADOR_TUDO_EXISTE =
            new VerificadorReferenciasExternasPreco() {
                @Override
                public boolean tabelaVendaExiste(String tabela) {
                    return true;
                }

                @Override
                public boolean produtoExiste(String codigoProduto) {
                    return true;
                }

                @Override
                public boolean condicaoPagamentoExiste(String condicaoPagamento) {
                    return true;
                }
            };

    private OperadoraCelularRepository operadoraCelularRepository;
    private PlanoCelularRepository planoCelularRepository;
    private PrecoCelularRepository precoCelularRepository;
    private GeradorCodigoPlanoTecnicoService geradorCodigoPlanoTecnicoService;
    private ImportacaoPrecoCelularService service;

    private LinhaImportacaoPreco linhaValida() {
        return new LinhaImportacaoPreco("96", "PROD1", "VIVO", "PLANO1", new BigDecimal("100.00"),
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), new BigDecimal("10.00"), "S", "01", "3");
    }

    @BeforeEach
    void setUp() {
        operadoraCelularRepository = mock(OperadoraCelularRepository.class);
        planoCelularRepository = mock(PlanoCelularRepository.class);
        precoCelularRepository = mock(PrecoCelularRepository.class);
        geradorCodigoPlanoTecnicoService = mock(GeradorCodigoPlanoTecnicoService.class);
        service = new ImportacaoPrecoCelularService(new ValidacaoImportacaoPrecoService(), operadoraCelularRepository,
                planoCelularRepository, precoCelularRepository, geradorCodigoPlanoTecnicoService);

        when(operadoraCelularRepository.findById("VIVO")).thenReturn(Optional.of(new OperadoraCelular("VIVO", BigDecimal.TEN)));
        when(planoCelularRepository.findById(new PlanoCelular.Chave("VIVO", "PLANO1")))
                .thenReturn(Optional.of(new PlanoCelular("VIVO", "PLANO1")));
        when(precoCelularRepository.findById(any())).thenReturn(Optional.empty());
        when(geradorCodigoPlanoTecnicoService.gerar()).thenReturn("000123");
    }

    @Test
    void registroNovoGeraCodigoPlanoTecnico() {
        service.importarArquivo(List.of(linhaValida()), VERIFICADOR_TUDO_EXISTE);

        var captor = org.mockito.ArgumentCaptor.forClass(PrecoCelular.class);
        verify(precoCelularRepository).save(captor.capture());
        assertThat(captor.getValue().getCodigoPlanoTecnico()).isEqualTo("000123");
        assertThat(captor.getValue().getDataCadastro()).isEqualTo(LocalDate.now());
    }

    @Test
    void registroExistenteNaoGeraNovoCodigoPlanoTecnicoMasAtualizaDataCadastro() {
        PrecoCelular existente = new PrecoCelular("96", "PROD1", "VIVO", "PLANO1");
        existente.setCodigoPlanoTecnico("999999");
        existente.setDataCadastro(LocalDate.of(2020, 1, 1));
        when(precoCelularRepository.findById(any())).thenReturn(Optional.of(existente));

        service.importarArquivo(List.of(linhaValida()), VERIFICADOR_TUDO_EXISTE);

        verify(geradorCodigoPlanoTecnicoService, never()).gerar();
        assertThat(existente.getCodigoPlanoTecnico()).isEqualTo("999999");
        assertThat(existente.getDataCadastro()).isEqualTo(LocalDate.now());
    }

    @Test
    void arquivoComPlanoNaoCadastradoEmFcadcelNaoGravaNada() {
        when(planoCelularRepository.findById(new PlanoCelular.Chave("VIVO", "PLANO1"))).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.importarArquivo(List.of(linhaValida()), VERIFICADOR_TUDO_EXISTE))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("Codigo de Plano nao cadastrado");
        verify(precoCelularRepository, never()).save(any());
    }
}
