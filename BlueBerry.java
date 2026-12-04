package BlubeBerry;

import java.awt.Color;
import java.util.Random;

import robocode.*;
import robocode.util.Utils;

public class BlueBerry extends AdvancedRobot {

	private final Random random = new Random();

	// localização do inimigo
	private String AlvoEncontrado = null;

	private double alvoX;
	private double alvoY;
	private double direcaoAlvo;
	private double velocidadeInimigo;
	private double energiaEnimigo = 100;

	private long ultimoScan = -1000;
	private long tempoScan = -1000;

	// movimento
	private int direcaoMovimento = 1;
	private double direcao;
	private long proximaDirecao = 0;

	private static final double roda_circulo = 200;
	private static final double Marge_parede = 150;

	@Override
	public void run() {
		setBodyColor(Color.blue);
		setGunColor(Color.blue);
		setRadarColor(Color.blue);
		setScanColor(Color.blue);
		setBulletColor(Color.blue);

		// Isso deixa cada parte do robô girar de forma independente, permitindo que o radar e a arma se movam separadamente do corpo.
		setAdjustGunForRobotTurn(true);
		setAdjustRadarForGunTurn(true);
		setAdjustRadarForRobotTurn(true);

		setMaxVelocity(8);
		direcao = random.nextDouble() * 2 * Math.PI;

		// Começa a varrer o radar para encontrar um oponente.
		setTurnRadarRightRadians(Double.POSITIVE_INFINITY);
		setAhead(120);

		while (true) {
			// Procura denovo se não encontramos um inimigo recentemente.
			if (getTime() - ultimoScan > 8) {
				setTurnRadarRightRadians(Double.POSITIVE_INFINITY);
			}

			// Para de usar uma posição de alvo desatualizada.
			if (getTime() - ultimoScan > 25) {
				AlvoEncontrado = null;
			}

			updateMovement();
			execute();
		}
	}

	@Override
	public void onScannedRobot(ScannedRobotEvent e) {
		boolean sameTarget = AlvoEncontrado != null && AlvoEncontrado.equals(e.getName());

		// Muda a direção da nossa órbita sempre que o robô rastreado perde energia.
		if (sameTarget && e.getEnergy() < energiaEnimigo) {
			changeDirectionRandomly();
		}

		if (!sameTarget) {
			AlvoEncontrado = e.getName();
		}

		energiaEnimigo = e.getEnergy();
		ultimoScan = getTime();
		tempoScan = getTime();

		// Calcula a posição do inimigo em coordenadas
		double absoluteBearing = getHeadingRadians() + e.getBearingRadians();

		alvoX = getX() + Math.sin(absoluteBearing) * e.getDistance();

		alvoY = getY() + Math.cos(absoluteBearing) * e.getDistance();

		direcaoAlvo = e.getHeadingRadians();
		velocidadeInimigo = e.getVelocity();

		// Mantém o radar travado no robô escaneado.
		double radarTurn = Utils.normalRelativeAngle( absoluteBearing - getRadarHeadingRadians());

		setTurnRadarRightRadians(radarTurn * 2.0);

		aimAndFire(e, absoluteBearing);
	}

	private void aimAndFire(
		ScannedRobotEvent e, double absoluteBearing) {

		double distance = e.getDistance();
		double power;

		// Se o inimigo estiver muito próximo, use um tiro mais forte. Se estiver mais longe, use um tiro mais fraco para economizar energia.
		if (distance < 200) {
			if (getEnergy() > 20) {
				power = 3.0;
			} else {
				// Atira com força média se tiver energia baixa
				power = 2;
			}
		} else if (distance <= 350) {
			power = 2;
		} else {
			power = 1.0;
		}

		// Velocidade da bala = 20 - 3 * poder da bala
		double bulletSpeed = 20 - 3 * power;

		// Estima posição do inimigo quando atirar
		double predictedX = alvoX;
		double predictedY = alvoY;

		for (int i = 0; i < 5; i++) {
			double dx = predictedX - getX();
			double dy = predictedY - getY();

			double velocidadeBala = Math.hypot(dx, dy) / bulletSpeed;

			predictedX = alvoX + Math.sin(direcaoAlvo) * velocidadeInimigo * velocidadeBala;

			predictedY = alvoY + Math.cos(direcaoAlvo) * velocidadeInimigo * velocidadeBala;

			// Mantém o previsto dentro do campo
			predictedX = clamp(predictedX, 18, getBattleFieldWidth() - 18);

			predictedY = clamp(predictedY, 18, getBattleFieldHeight() - 18);
		}

		// Robocode usa 0 graus como norte
		double aimAngle = Math.atan2(predictedX - getX(), predictedY - getY());
		double gunTurn = Utils.normalRelativeAngle( aimAngle - getGunHeadingRadians());
		setTurnGunRightRadians(gunTurn);

		// Atira quando estiver alinhado
		if (Math.abs(gunTurn) < Math.toRadians(4)) {
			setFire(power);
		}
	}

	private void updateMovement() {
		if (getTime() >= proximaDirecao) {
			changeDirectionRandomly();
		}

		double battlefieldWidth = getBattleFieldWidth();
		double battlefieldHeight = getBattleFieldHeight();

		double x = getX();
		double y = getY();

		boolean hasFreshTarget = AlvoEncontrado != null && getTime() - ultimoScan <= 25;

		double desiredHeading;

		if (hasFreshTarget) {
			// Estima para onde o alvo foi desde o último scan
			double age = getTime() - tempoScan;

			double predictedalvoX = clamp(alvoX + Math.sin(direcaoAlvo) * velocidadeInimigo * age, 18, battlefieldWidth - 18);

			double predictedalvoY = clamp(alvoY + Math.cos(direcaoAlvo) * velocidadeInimigo * age, 18, battlefieldHeight - 18);

			double dx = predictedalvoX - x;
			double dy = predictedalvoY - y;

			double distance = Math.hypot(dx, dy);

			double angleToTarget = Math.atan2(dx, dy);

			// Mantem o círculo
			double offsetDegrees = 90 + clamp((roda_circulo - distance) * 0.25, -35, 35);

			// Se tiver perto do alvo, corre
			if (distance < 120) {
				offsetDegrees = 170;
			}

			desiredHeading = angleToTarget + direcaoMovimento * Math.toRadians(offsetDegrees);

		} else {
			// Se não achar ninguém, continua procurando
			desiredHeading = direcao;
		}

		// Detecta a parede e move pra fora
		boolean nearWall = x < Marge_parede || x > battlefieldWidth - Marge_parede || y < Marge_parede || y > battlefieldHeight - Marge_parede;

		if (nearWall) {
			// Vira pra dentro da arena e anda devagar
			double angleToCenter = Math.atan2(battlefieldWidth / 2.0 - x, battlefieldHeight / 2.0 - y);
			desiredHeading = angleToCenter;
			setMaxVelocity(8);
		}

		double turn = Utils.normalRelativeAngle( desiredHeading - getHeadingRadians());

		setTurnRightRadians(turn);

		// Começa um novo ciclo para andar
		if (Math.abs(getDistanceRemaining()) < 15) {
			double distanceToMove = nearWall ? 100 + random.nextDouble() * 80 : 80 + random.nextDouble() * 120;

			setAhead(distanceToMove);
		}
	}

	private void changeDirectionRandomly() {
		// Inverte direção
		direcaoMovimento *= -1;

		// Muda velocidade
		setMaxVelocity(4 + random.nextDouble() * 4);

		// Escolhe outra direção pra ir
		direcao = random.nextDouble() * 2 * Math.PI;

		// Muda de direção aleatóriamente
		proximaDirecao = getTime() + 20 + random.nextInt(35);

		setAhead(100 + random.nextDouble() * 120);
	}

	private double clamp(
			double value, double min, double max) {

		return Math.max(min, Math.min(max, value));
	}

	@Override
	public void onHitByBullet(HitByBulletEvent e) {
		// Se toma tiro, muda de velocidade
		changeDirectionRandomly();
	}

	@Override
	public void onHitWall(HitWallEvent e) {
		// Se por qualquer motivo bater na parede, muda de direção
		changeDirectionRandomly();
	}

	@Override
	public void onHitRobot(HitRobotEvent e) {
		// Se acertar outro bot, muda direção
		changeDirectionRandomly();
	}

	@Override
	public void onRobotDeath(RobotDeathEvent e) {
		if (e.getName().equals(AlvoEncontrado)) {
			AlvoEncontrado = null;
			ultimoScan = -1000;
		}
	}
	//Roda roda jequiti se ganhar
	@Override
	public void onWin(WinEvent e) {
		turnRight(36000);
	}
}