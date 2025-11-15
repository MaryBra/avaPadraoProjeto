import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * PADRÃO STATE APLICADO
 * Justificativa: Gerenciar estados complexos com transições condicionais e prevenir estados perigosos
 * Princípios SOLID: SRP, OCP, LSP, ISP, DIP
 */

// Classes de dados imutáveis
class Temperatura { 
    private final double celsius; 
    public Temperatura(double c) { celsius = c; } 
    public double getCelsius() { return celsius; } 
}

class Pressao { 
    private final double bar; 
    public Pressao(double b) { bar = b; } 
    public double getBar() { return bar; } 
}

class NivelRadiacao { 
    private final double sievert; 
    public NivelRadiacao(double s) { sievert = s; } 
    public double getSievert() { return sievert; } 
}

// Interface State - ISP: Interface específica para estados de usina
interface EstadoUsina {
    void monitorar(Temperatura temperatura, Pressao pressao, NivelRadiacao radiacao, UsinaContext context);
    void entrarModoManutencao(UsinaContext context);
    void sairModoManutencao(UsinaContext context);
    boolean podeTransicionarPara(EstadoUsina novoEstado, UsinaContext context);
    String getNome();
    String getDescricao();
}

// Contexto da usina - DIP: Depende da abstração EstadoUsina
class UsinaContext {
    private EstadoUsina estadoAtual;
    private final AtomicBoolean emManutencao = new AtomicBoolean(false);
    private long tempoAlertaVermelho = 0;
    private boolean sistemaResfriamentoFuncional = true;
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(1);
    
    public UsinaContext() {
        this.estadoAtual = new DesligadaState();
        iniciarMonitoramentoContinuo();
    }
    
    public void setEstado(EstadoUsina estado) {
        if (!emManutencao.get()) {
            if (estadoAtual.podeTransicionarPara(estado, this)) {
                System.out.printf("✅ Transição permitida: %s → %s%n", 
                                estadoAtual.getNome(), estado.getNome());
                this.estadoAtual = estado;
                logEstadoAtual();
            } else {
                System.out.printf("❌ Transição bloqueada: %s → %s%n", 
                                estadoAtual.getNome(), estado.getNome());
            }
        } else {
            System.out.println("🔧 Transição bloqueada - Modo manutenção ativo");
        }
    }
    
    public void monitorar(Temperatura temp, Pressao pressao, NivelRadiacao radiacao) {
        estadoAtual.monitorar(temp, pressao, radiacao, this);
    }
    
    public void entrarModoManutencao() {
        estadoAtual.entrarModoManutencao(this);
    }
    
    public void sairModoManutencao() {
        estadoAtual.sairModoManutencao(this);
    }
    
    public void setEmManutencao(boolean emManutencao) {
        this.emManutencao.set(emManutencao);
        System.out.println(emManutencao ? "🔧 MODO MANUTENÇÃO ATIVADO" : "🔧 MODO MANUTENÇÃO DESATIVADO");
    }
    
    public boolean isEmManutencao() {
        return emManutencao.get();
    }
    
    public void setTempoAlertaVermelho(long tempo) {
        this.tempoAlertaVermelho = tempo;
    }
    
    public long getTempoAlertaVermelho() {
        return tempoAlertaVermelho;
    }
    
    public void setSistemaResfriamentoFuncional(boolean funcional) {
        this.sistemaResfriamentoFuncional = funcional;
        System.out.println(funcional ? "❄️ Sistema de resfriamento OPERACIONAL" : "🔥 Sistema de resfriamento FALHOU");
    }
    
    public boolean isSistemaResfriamentoFuncional() {
        return sistemaResfriamentoFuncional;
    }
    
    public String getEstadoAtual() {
        return estadoAtual.getNome();
    }
    
    public String getDescricaoEstadoAtual() {
        return estadoAtual.getDescricao();
    }
    
    private void iniciarMonitoramentoContinuo() {
        scheduler.scheduleAtFixedRate(() -> {
            if (!emManutencao.get()) {
                double tempAtual = 200 + Math.random() * 300; // Simulação
                Temperatura temp = new Temperatura(tempAtual);
                Pressao pressao = new Pressao(100 + Math.random() * 100);
                NivelRadiacao radiacao = new NivelRadiacao(0.1 + Math.random() * 2.0);
                
                monitorar(temp, pressao, radiacao);
            }
        }, 0, 2, TimeUnit.SECONDS);
    }
    
    private void logEstadoAtual() {
        System.out.printf("📊 Estado atual: %s - %s%n", 
                         estadoAtual.getNome(), estadoAtual.getDescricao());
    }
    
    public void shutdown() {
        scheduler.shutdown();
    }
}

// Implementações dos estados - SRP: Cada estado tem responsabilidade única
class DesligadaState implements EstadoUsina {
    @Override
    public void monitorar(Temperatura temperatura, Pressao pressao, NivelRadiacao radiacao, UsinaContext context) {
        if (temperatura.getCelsius() > 80 && !context.isEmManutencao()) {
            context.setEstado(new OperacaoNormalState());
        }
    }
    
    @Override
    public void entrarModoManutencao(UsinaContext context) {
        context.setEmManutencao(true);
    }
    
    @Override
    public void sairModoManutencao(UsinaContext context) {
        context.setEmManutencao(false);
    }
    
    @Override
    public boolean podeTransicionarPara(EstadoUsina novoEstado, UsinaContext context) {
        // Desligada pode ir para OperacaoNormal ou permanecer em manutenção
        return novoEstado instanceof OperacaoNormalState || novoEstado instanceof DesligadaState;
    }
    
    @Override
    public String getNome() { return "DESLIGADA"; }
    
    @Override
    public String getDescricao() { return "Usina desligada - temperatura baixa"; }
}

class OperacaoNormalState implements EstadoUsina {
    @Override
    public void monitorar(Temperatura temperatura, Pressao pressao, NivelRadiacao radiacao, UsinaContext context) {
        if (temperatura.getCelsius() > 300) {
            context.setEstado(new AlertaAmareloState());
        } else if (temperatura.getCelsius() < 50) {
            context.setEstado(new DesligadaState());
        }
    }
    
    @Override
    public void entrarModoManutencao(UsinaContext context) {
        context.setEmManutencao(true);
    }
    
    @Override
    public void sairModoManutencao(UsinaContext context) {
        context.setEmManutencao(false);
    }
    
    @Override
    public boolean podeTransicionarPara(EstadoUsina novoEstado, UsinaContext context) {
        return novoEstado instanceof AlertaAmareloState || 
               novoEstado instanceof DesligadaState ||
               novoEstado instanceof OperacaoNormalState;
    }
    
    @Override
    public String getNome() { return "OPERACAO_NORMAL"; }
    
    @Override
    public String getDescricao() { return "Operação dentro dos parâmetros normais"; }
}

class AlertaAmareloState implements EstadoUsina {
    private long inicioTemperaturaAlta = 0;
    
    @Override
    public void monitorar(Temperatura temperatura, Pressao pressao, NivelRadiacao radiacao, UsinaContext context) {
        if (temperatura.getCelsius() > 400) {
            if (inicioTemperaturaAlta == 0) {
                inicioTemperaturaAlta = System.currentTimeMillis();
                System.out.println("⚠️ Temperatura crítica detectada - iniciando contagem 30s");
            } else if (System.currentTimeMillis() - inicioTemperaturaAlta > 30000) {
                context.setTempoAlertaVermelho(System.currentTimeMillis());
                context.setEstado(new AlertaVermelhoState());
            }
        } else {
            inicioTemperaturaAlta = 0;
            if (temperatura.getCelsius() < 280) {
                context.setEstado(new OperacaoNormalState());
            }
        }
    }
    
    @Override
    public void entrarModoManutencao(UsinaContext context) {
        context.setEmManutencao(true);
    }
    
    @Override
    public void sairModoManutencao(UsinaContext context) {
        context.setEmManutencao(false);
    }
    
    @Override
    public boolean podeTransicionarPara(EstadoUsina novoEstado, UsinaContext context) {
        // Previne transição direta para emergência
        return !(novoEstado instanceof EmergenciaState);
    }
    
    @Override
    public String getNome() { return "ALERTA_AMARELO"; }
    
    @Override
    public String getDescricao() { return "Alerta amarelo - temperatura elevada"; }
}

class AlertaVermelhoState implements EstadoUsina {
    @Override
    public void monitorar(Temperatura temperatura, Pressao pressao, NivelRadiacao radiacao, UsinaContext context) {
        if (!context.isSistemaResfriamentoFuncional()) {
            context.setEstado(new EmergenciaState());
        } else if (temperatura.getCelsius() < 350) {
            context.setEstado(new AlertaAmareloState());
        }
    }
    
    @Override
    public void entrarModoManutencao(UsinaContext context) {
        context.setEmManutencao(true);
    }
    
    @Override
    public void sairModoManutencao(UsinaContext context) {
        context.setEmManutencao(false);
    }
    
    @Override
    public boolean podeTransicionarPara(EstadoUsina novoEstado, UsinaContext context) {
        // Alerta vermelho pode ir para emergência ou voltar para amarelo
        return novoEstado instanceof EmergenciaState || 
               novoEstado instanceof AlertaAmareloState;
    }
    
    @Override
    public String getNome() { return "ALERTA_VERMELHO"; }
    
    @Override
    public String getDescricao() { return "Alerta vermelho - condições críticas"; }
}

class EmergenciaState implements EstadoUsina {
    @Override
    public void monitorar(Temperatura temperatura, Pressao pressao, NivelRadiacao radiacao, UsinaContext context) {
        // Estado de emergência - requer intervenção manual
        System.out.println("🚨 EMERGÊNCIA - Intervenção manual necessária! Desligamento automático iniciado.");
    }
    
    @Override
    public void entrarModoManutencao(UsinaContext context) {
        // Em emergência, já está em modo crítico - não pode entrar em manutenção normal
        System.out.println("🚨 Não é possível entrar em manutenção durante estado de EMERGÊNCIA");
    }
    
    @Override
    public void sairModoManutencao(UsinaContext context) {
        // Não pode sair diretamente da emergência
        System.out.println("🚨 Não é possível sair do estado de EMERGÊNCIA automaticamente");
    }
    
    @Override
    public boolean podeTransicionarPara(EstadoUsina novoEstado, UsinaContext context) {
        // Emergência é estado final - requer reset manual
        return false;
    }
    
    @Override
    public String getNome() { return "EMERGENCIA"; }
    
    @Override
    public String getDescricao() { return "Estado de emergência - desligamento de segurança"; }
}

// Demonstração do uso
public class Questao3 {
    public static void main(String[] args) throws InterruptedException {
        System.out.println("=== DEMONSTRAÇÃO STATE PATTERN - USINA NUCLEAR ===\n");
        
        UsinaContext usina = new UsinaContext();
        
        // Simulação de cenários
        System.out.println("1. Situação normal:");
        Thread.sleep(5000);
        
        System.out.println("\n2. Simulando falha no resfriamento:");
        usina.setSistemaResfriamentoFuncional(false);
        Thread.sleep(3000);
        
        System.out.println("\n3. Ativando modo manutenção:");
        usina.entrarModoManutencao();
        Thread.sleep(3000);
        
        System.out.println("\n4. Saindo do modo manutenção:");
        usina.sairModoManutencao();
        Thread.sleep(3000);
        
        System.out.println("\n5. Restaurando sistema de resfriamento:");
        usina.setSistemaResfriamentoFuncional(true);
        Thread.sleep(5000);
        
        usina.shutdown();
    }
}