package com.app.dashboard.service;

import com.app.auth.security.UsuarioAutenticadoProvider;
import com.app.dashboard.model.dto.CardsResumoResponse;
import com.app.dashboard.model.dto.PontoEvolucaoResponse;
import com.app.dashboard.model.dto.ProdutoMaisVendidoResponse;
import com.app.dashboard.model.dto.UltimoPedidoResponse;
import com.app.dashboard.repository.DashboardRepository;
import com.app.dashboard.repository.DashboardRepository.ResumoPeriodo;
import com.app.usuario.model.entity.Usuario;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Regras do dashboard: resolve os períodos e monta as respostas.
 * Os cálculos são feitos no MongoDB pelas agregações do {@link DashboardRepository}.
 */
@Service
public class DashboardService {

    private static final int LIMITE_ULTIMOS_PEDIDOS = 10;
    private static final int LIMITE_TOP_PRODUTOS = 3;
    private static final DateTimeFormatter FORMATO_MES = DateTimeFormatter.ofPattern("yyyy-MM");
    private static final DateTimeFormatter FORMATO_DIA = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final DashboardRepository dashboardRepository;
    private final UsuarioAutenticadoProvider usuarioAutenticadoProvider;

    public DashboardService(
            DashboardRepository dashboardRepository,
            UsuarioAutenticadoProvider usuarioAutenticadoProvider
    ) {
        this.dashboardRepository = dashboardRepository;
        this.usuarioAutenticadoProvider = usuarioAutenticadoProvider;
    }

    public CardsResumoResponse buscarCardsResumo(LocalDate dataInicial, LocalDate dataFinal, String clienteId) {
        Usuario usuario = usuarioAutenticadoProvider.obterUsuarioAutenticado();
        LocalDate[] periodoAtual = resolverPeriodo(dataInicial, dataFinal);
        LocalDate[] periodoAnterior = resolverPeriodoAnterior(periodoAtual[0], periodoAtual[1]);

        ResumoPeriodo atual = dashboardRepository.resumirPeriodo(usuario.getId(), periodoAtual[0], periodoAtual[1], clienteId);
        ResumoPeriodo anterior = dashboardRepository.resumirPeriodo(usuario.getId(), periodoAnterior[0], periodoAnterior[1], clienteId);

        return new CardsResumoResponse(
                atual.faturamento(),
                calcularCrescimentoPercentual(atual.faturamento(), anterior.faturamento()),
                atual.pedidos(),
                calcularCrescimentoPercentual(BigDecimal.valueOf(atual.pedidos()), BigDecimal.valueOf(anterior.pedidos())),
                atual.clientes(),
                atual.clientes() - anterior.clientes()
        );
    }

    public List<PontoEvolucaoResponse> buscarEvolucao(LocalDate dataInicial, LocalDate dataFinal, String clienteId) {
        Usuario usuario = usuarioAutenticadoProvider.obterUsuarioAutenticado();
        LocalDate[] periodo = resolverPeriodo(dataInicial, dataFinal);

        boolean agruparPorMes = ChronoUnit.DAYS.between(periodo[0], periodo[1]) > 30;
        DateTimeFormatter formato = agruparPorMes ? FORMATO_MES : FORMATO_DIA;

        Map<String, BigDecimal> agrupado = dashboardRepository.faturamentoPorPeriodo(
                usuario.getId(), periodo[0], periodo[1], clienteId, agruparPorMes);

        // O banco só devolve os dias/meses com venda; os demais entram com zero para o gráfico ficar contínuo
        return gerarChavesPeriodo(periodo[0], periodo[1], agruparPorMes).stream()
                .map(data -> data.format(formato))
                .map(chave -> new PontoEvolucaoResponse(chave, agrupado.getOrDefault(chave, BigDecimal.ZERO)))
                .toList();
    }

    public List<UltimoPedidoResponse> buscarUltimosPedidos(LocalDate dataInicial, LocalDate dataFinal, String clienteId) {
        Usuario usuario = usuarioAutenticadoProvider.obterUsuarioAutenticado();
        LocalDate[] periodo = resolverPeriodo(dataInicial, dataFinal);

        return dashboardRepository.ultimosPedidos(
                usuario.getId(), periodo[0], periodo[1], clienteId, LIMITE_ULTIMOS_PEDIDOS);
    }

    public List<ProdutoMaisVendidoResponse> buscarTopProdutos(LocalDate dataInicial, LocalDate dataFinal, String clienteId) {
        Usuario usuario = usuarioAutenticadoProvider.obterUsuarioAutenticado();
        LocalDate[] periodo = resolverPeriodo(dataInicial, dataFinal);

        return dashboardRepository.produtosMaisVendidos(
                usuario.getId(), periodo[0], periodo[1], clienteId, LIMITE_TOP_PRODUTOS);
    }

    private List<LocalDate> gerarChavesPeriodo(LocalDate inicio, LocalDate fim, boolean agruparPorMes) {
        List<LocalDate> chaves = new ArrayList<>();

        if (agruparPorMes) {
            LocalDate cursor = inicio.with(TemporalAdjusters.firstDayOfMonth());
            LocalDate limite = fim.with(TemporalAdjusters.firstDayOfMonth());
            while (!cursor.isAfter(limite)) {
                chaves.add(cursor);
                cursor = cursor.plusMonths(1);
            }
        } else {
            LocalDate cursor = inicio;
            while (!cursor.isAfter(fim)) {
                chaves.add(cursor);
                cursor = cursor.plusDays(1);
            }
        }

        return chaves;
    }

    private LocalDate[] resolverPeriodo(LocalDate dataInicial, LocalDate dataFinal) {
        if (dataInicial != null && dataFinal != null) {
            return new LocalDate[]{dataInicial, dataFinal};
        }
        LocalDate hoje = LocalDate.now();
        return new LocalDate[]{hoje.with(TemporalAdjusters.firstDayOfMonth()), hoje};
    }

    private LocalDate[] resolverPeriodoAnterior(LocalDate inicio, LocalDate fim) {
        long duracaoDias = ChronoUnit.DAYS.between(inicio, fim) + 1;
        LocalDate fimAnterior = inicio.minusDays(1);
        LocalDate inicioAnterior = fimAnterior.minusDays(duracaoDias - 1);
        return new LocalDate[]{inicioAnterior, fimAnterior};
    }

    private Double calcularCrescimentoPercentual(BigDecimal atual, BigDecimal anterior) {
        if (anterior.compareTo(BigDecimal.ZERO) == 0) {
            return atual.compareTo(BigDecimal.ZERO) > 0 ? 100.0 : 0.0;
        }
        return atual.subtract(anterior)
                .divide(anterior, 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100))
                .doubleValue();
    }

}
