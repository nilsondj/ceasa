package br.com.fastshop.gan.diversos.correio.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.diversos.correio.domain.ObjetoPostal;
import br.com.fastshop.gan.diversos.correio.repository.ObjetoPostalRepository;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida o pré-cadastro de objeto postal: novo, atualização de disponível, e skip silencioso. */
class CadastroObjetoPostalServiceTest {

    private ObjetoPostalRepository repository;
    private CadastroObjetoPostalService service;

    @BeforeEach
    void setUp() {
        repository = mock(ObjetoPostalRepository.class);
        service = new CadastroObjetoPostalService(repository);
    }

    @Test
    void cadastraNovoObjetoQuandoNaoExiste() {
        when(repository.findByNumeroSequencialAndFilialObjeto(1L, "01")).thenReturn(Optional.empty());

        boolean aceito = service.cadastrar(1L, "01", "S", "OBJ1", LocalDate.now());

        assertThat(aceito).isTrue();
        verify(repository, times(1)).save(any());
    }

    @Test
    void atualizaValidadeDeObjetoDisponivelSemValidade() {
        ObjetoPostal existente = new ObjetoPostal();
        existente.setNumeroSequencial(1L);
        existente.setFilialObjeto("01");
        existente.setNumeroDocumento(0L);
        existente.setValidade(null);
        when(repository.findByNumeroSequencialAndFilialObjeto(1L, "01")).thenReturn(Optional.of(existente));

        boolean aceito = service.cadastrar(1L, "01", "S", "OBJ1", LocalDate.now());

        assertThat(aceito).isTrue();
        assertThat(existente.getValidade()).isNotNull();
    }

    @Test
    void ignoraSilenciosamenteQuandoObjetoJaEstaEmUso() {
        ObjetoPostal existente = new ObjetoPostal();
        existente.setNumeroSequencial(1L);
        existente.setFilialObjeto("01");
        existente.setNumeroDocumento(555L);
        when(repository.findByNumeroSequencialAndFilialObjeto(1L, "01")).thenReturn(Optional.of(existente));

        boolean aceito = service.cadastrar(1L, "01", "S", "OBJ1", LocalDate.now());

        assertThat(aceito).isFalse();
        verify(repository, times(0)).save(any());
    }

    @Test
    void ignoraSilenciosamenteQuandoObjetoDisponivelJaTemValidade() {
        ObjetoPostal existente = new ObjetoPostal();
        existente.setNumeroSequencial(1L);
        existente.setFilialObjeto("01");
        existente.setNumeroDocumento(0L);
        existente.setValidade(LocalDate.now().plusDays(30));
        when(repository.findByNumeroSequencialAndFilialObjeto(1L, "01")).thenReturn(Optional.of(existente));

        boolean aceito = service.cadastrar(1L, "01", "S", "OBJ1", LocalDate.now());

        assertThat(aceito).isFalse();
    }
}
