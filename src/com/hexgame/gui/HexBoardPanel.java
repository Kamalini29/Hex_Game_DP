package com.hexgame.gui;

import com.hexgame.logic.HexGame;
import com.hexgame.logic.HexAI;
import javax.swing.*;
import java.awt.*;
import java.awt.geom.Path2D;
import java.awt.event.*;

public class HexBoardPanel extends JPanel {
    private final HexGame game;
    private final double hexRadius = 25.0;
    private final double hexHeight = Math.sqrt(3) * hexRadius;

    private int hoveredR = -1;
    private int hoveredC = -1;

    private final Color COLOR_BG = Color.decode("#0a0a0a");
    private final Color COLOR_HEX = Color.decode("#3a3a3a");
    private final Color COLOR_HOVER = Color.decode("#5a5a5a");
    private final Color COLOR_RED = Color.decode("#ff4757");
    private final Color COLOR_BLUE = Color.decode("#3742fa");
    private final Color COLOR_BORDER = Color.BLACK;

    private SidePanel sidePanel;
    private final HexAI ai;

    public void setSidePanel(SidePanel sidePanel) {
        this.sidePanel = sidePanel;
    }

    public HexBoardPanel(HexGame game) {
        this.game = game;
        this.ai = new HexAI(game);
        setBackground(COLOR_BG);
        setOpaque(true);

        MouseAdapter mouseAdapter = new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                updateHover(e.getPoint());
            }

            @Override
            public void mousePressed(MouseEvent e) {
                if (game.getWinner() != HexGame.Player.NONE)
                    return;
                if (game.getCurrentPlayer() != game.getHumanPlayer())
                    return; // Only human can click

                if (hoveredR != -1 && hoveredC != -1) {
                    int r = hoveredR;
                    int c = hoveredC;
                    if (game.makeMove(r, c)) {
                        sidePanel.addMove(r, c, game.getHumanPlayer());
                        sidePanel.updateUIState();
                        repaint();

                        if (game.getWinner() == HexGame.Player.NONE) {
                            HexBoardPanel.this.triggerAI();
                        }
                    }
                }
            }

            @Override
            public void mouseExited(MouseEvent e) {
                hoveredR = -1;
                hoveredC = -1;
                repaint();
            }
        };

        addMouseListener(mouseAdapter);
        addMouseMotionListener(mouseAdapter);
    }

    public void triggerAI() {
        if (game.getWinner() != HexGame.Player.NONE || game.getCurrentPlayer() == game.getHumanPlayer()) {
            return;
        }

        Timer aiTimer = new Timer(500, evt -> {
            int[] aiMove = ai.getBestMove();
            if (aiMove != null) {
                game.makeMove(aiMove[0], aiMove[1]);
                sidePanel.addMove(aiMove[0], aiMove[1], game.getAIPlayer());
                sidePanel.setAIExplanation("AI played (" + aiMove[0] + ", " + aiMove[1] + ")");
                sidePanel.updateUIState();
                repaint();

                // If AI needs to move again (shouldn't happen in standard Hex, but for
                // robustness)
                if (game.getWinner() == HexGame.Player.NONE && game.getCurrentPlayer() == game.getAIPlayer()) {
                    triggerAI();
                }
            }
        });
        aiTimer.setRepeats(false);
        aiTimer.start();
    }

    private void updateHover(Point p) {
        int oldR = hoveredR, oldC = hoveredC;
        hoveredR = -1;
        hoveredC = -1;

        int size = game.getSize();
        for (int r = 0; r < size; r++) {
            for (int c = 0; c < size; c++) {
                if (getHexPolygon(r, c).contains(p)) {
                    hoveredR = r;
                    hoveredC = c;
                    setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                    break;
                }
            }
        }
        if (hoveredR == -1)
            setCursor(Cursor.getDefaultCursor());
        if (oldR != hoveredR || oldC != hoveredC)
            repaint();
    }

    private Path2D getHexPolygon(int r, int c) {
        double offsetX = getWidth() / 2.0;
        double offsetY = getHeight() / 2.0;

        // Transformed coordinates for diamond view (rotated by ~30 deg to align flat
        // top better)
        // Adjusting calculations for 11x11 grid centered

        // Correct diamond formula:
        double x = offsetX + (c - r) * (hexRadius * 1.5);
        double y = offsetY + (r + c - (game.getSize() - 1)) * (hexHeight / 2.0);

        Path2D path = new Path2D.Double();
        for (int i = 0; i < 6; i++) {
            double angle = Math.toRadians(60 * i);
            double vx = x + hexRadius * Math.cos(angle);
            double vy = y + hexRadius * Math.sin(angle);
            if (i == 0)
                path.moveTo(vx, vy);
            else
                path.lineTo(vx, vy);
        }
        path.closePath();
        return path;
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        int size = game.getSize();
        for (int r = 0; r < size; r++) {
            for (int c = 0; c < size; c++) {
                drawHexagon(g2, r, c);
            }
        }

        drawGlowingBorders(g2);
    }

    private void drawHexagon(Graphics2D g2, int r, int c) {
        Path2D poly = getHexPolygon(r, c);
        HexGame.Player cell = game.getBoard()[r][c];

        if (cell == HexGame.Player.RED) {
            g2.setColor(COLOR_RED);
        } else if (cell == HexGame.Player.BLUE) {
            g2.setColor(COLOR_BLUE);
        } else if (r == hoveredR && c == hoveredC) {
            g2.setColor(COLOR_HOVER);
        } else {
            g2.setColor(COLOR_HEX);
        }

        g2.fill(poly);
        g2.setColor(COLOR_BORDER);
        g2.setStroke(new BasicStroke(1.0f));
        g2.draw(poly);
    }

    private void drawGlowingBorders(Graphics2D g2) {
        int size = game.getSize();

        // Top-Left (r=0): RED
        // Bottom-Right (r=size-1): RED
        // Top-Right (c=size-1): BLUE
        // Bottom-Left (c=0): BLUE

        drawGlowLine(g2, 0, true, COLOR_RED); // Top-Left
        drawGlowLine(g2, size - 1, true, COLOR_RED); // Bottom-Right
        drawGlowLine(g2, size - 1, false, COLOR_BLUE); // Top-Right
        drawGlowLine(g2, 0, false, COLOR_BLUE); // Bottom-Left
    }

    private void drawGlowLine(Graphics2D g2, int index, boolean isRow, Color color) {
        int size = game.getSize();

        for (int i = 0; i < size; i++) {
            int r = isRow ? index : i;
            int c = isRow ? i : index;
            Path2D poly = getHexPolygon(r, c);

            // This is a simplification: drawing the edge would be better.
            // Tracing the outer vertices of the boundary hexagons.
            // For now, let's just highlight the boundary hexagons with a thick stroke.
            g2.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 50));
            g2.setStroke(new BasicStroke(8.0f));
            g2.draw(poly);
            g2.setColor(color);
            g2.setStroke(new BasicStroke(3.0f));
            g2.draw(poly);
        }
    }
}
