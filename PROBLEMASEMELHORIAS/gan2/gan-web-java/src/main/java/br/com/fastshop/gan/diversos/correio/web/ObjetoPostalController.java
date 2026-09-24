package br.com.fastshop.gan.diversos.correio.web;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.diversos.correio.domain.ObjetoPostal;
import br.com.fastshop.gan.diversos.correio.repository.ObjetoPostalRepository;
import br.com.fastshop.gan.diversos.correio.service.CadastroObjetoPostalService;
import br.com.fastshop.gan.diversos.correio.service.CancelamentoObjetoPostalService;
import br.com.fastshop.gan.diversos.correio.service.ReservaObjetoPostalService;
import br.com.fastshop.gan.diversos.correio.web.dto.CadastrarObjetoPostalRequest;
import br.com.fastshop.gan.diversos.correio.web.dto.ReservarRomaneioRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/diversos/objetos-postais")
public class ObjetoPostalController {

    private final CadastroObjetoPostalService cadastroObjetoPostalService;
    private final ReservaObjetoPostalService reservaObjetoPostalService;
    private final CancelamentoObjetoPostalService cancelamentoObjetoPostalService;
    private final ObjetoPostalRepository repository;

    public ObjetoPostalController(CadastroObjetoPostalService cadastroObjetoPostalService,
                                   ReservaObjetoPostalService reservaObjetoPostalService,
                                   CancelamentoObjetoPostalService cancelamentoObjetoPostalService,
                                   ObjetoPostalRepository repository) {
        this.cadastroObjetoPostalService = cadastroObjetoPostalService;
        this.reservaObjetoPostalService = reservaObjetoPostalService;
        this.cancelamentoObjetoPostalService = cancelamentoObjetoPostalService;
        this.repository = repository;
    }

    @PostMapping
    public boolean cadastrar(@Valid @RequestBody CadastrarObjetoPostalRequest request) {
        return cadastroObjetoPostalService.cadastrar(request.numeroSequencial(), request.filialObjeto(),
                request.tipo(), request.codigoObjeto(), request.validade());
    }

    @PostMapping("/reservar-romaneio")
    public List<ObjetoPostal> reservarRomaneio(@Valid @RequestBody ReservarRomaneioRequest request) {
        return reservaObjetoPostalService.reservarRomaneio(request.empresa(), request.filial(), request.romaneio(),
                request.data(), request.itens());
    }

    @PostMapping("/{id}/cancelar")
    public ObjetoPostal cancelar(@PathVariable Long id) {
        ObjetoPostal objeto = repository.findById(id)
                .orElseThrow(() -> new RegraNegocioException("Objeto postal nao encontrado: " + id));
        cancelamentoObjetoPostalService.cancelar(objeto);
        return repository.save(objeto);
    }
}
