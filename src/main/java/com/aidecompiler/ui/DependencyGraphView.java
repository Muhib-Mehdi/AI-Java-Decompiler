package com.aidecompiler.ui;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
public class DependencyGraphView extends ScrollPane {
    private final Canvas canvas;
    private final Pane container;
    private final List<GraphNode> nodes = new ArrayList<>();
    private final List<GraphEdge> edges = new ArrayList<>();
    private final Map<String, GraphNode> nodeMap = new HashMap<>();
    private final Map<String, Set<String>> classDependencies = new HashMap<>();
    private double canvasWidth = 1200;
    private double canvasHeight = 800;
    public DependencyGraphView() {
        this.canvas = new Canvas(canvasWidth, canvasHeight);
        this.container = new Pane(canvas);
        container.setStyle("-fx-background-color: #1a1a2e;");
        setContent(container);
        setPannable(true);
        setStyle("-fx-background-color: #1a1a2e; -fx-background: #1a1a2e;");
        setFitToWidth(true);
        setFitToHeight(true);
        canvas.setOnMouseMoved(this::handleMouseMove);
        javafx.application.Platform.runLater(this::render);
    }
    private GraphNode hoveredNode = null;
    private void handleMouseMove(MouseEvent e) {
        double mx = e.getX();
        double my = e.getY();
        GraphNode found = null;
        for (GraphNode node : nodes) {
            double dist = Math.sqrt(Math.pow(mx - node.x, 2) + Math.pow(my - node.y, 2));
            if (dist < 15) {
                found = node;
                break;
            }
        }
        if (found != hoveredNode) {
            hoveredNode = found;
            render();
        }
    }
    public void analyze(ClassNode classNode) {
        nodes.clear();
        edges.clear();
        nodeMap.clear();
        classDependencies.clear();
        String className = classNode.name.replace('/', '.');
        GraphNode centerNode = new GraphNode(className, canvasWidth / 2, canvasHeight / 2, Color.web("#00c6ff"));
        nodes.add(centerNode);
        nodeMap.put(className, centerNode);
        Set<String> deps = new HashSet<>();
        if (classNode.fields != null) {
            for (FieldNode field : classNode.fields) {
                String type = extractType(field.desc);
                if (type != null && !type.equals(className)) {
                    deps.add(type);
                }
            }
        }
        for (MethodNode method : classNode.methods) {
            String returnType = extractType(method.desc.substring(method.desc.lastIndexOf(')') + 1));
            if (returnType != null && !returnType.equals(className)) {
                deps.add(returnType);
            }
        }
        if (classNode.superName != null && !classNode.superName.equals("java/lang/Object")) {
            deps.add(classNode.superName.replace('/', '.'));
        }
        if (classNode.interfaces != null) {
            for (String iface : classNode.interfaces) {
                deps.add(iface.replace('/', '.'));
            }
        }
        int i = 0;
        int total = deps.size();
        double radius = Math.min(canvasWidth, canvasHeight) / 3;
        for (String dep : deps) {
            double angle = (2 * Math.PI * i) / Math.max(total, 1);
            double x = canvasWidth / 2 + radius * Math.cos(angle);
            double y = canvasHeight / 2 + radius * Math.sin(angle);
            Color color = isJavaType(dep) ? Color.web("#666666") : Color.web("#f39c12");
            GraphNode depNode = new GraphNode(dep, x, y, color);
            nodes.add(depNode);
            nodeMap.put(dep, depNode);
            edges.add(new GraphEdge(centerNode, depNode));
            i++;
        }
        render();
    }
    public void analyzeFolder(Path folder) throws IOException {
        nodes.clear();
        edges.clear();
        nodeMap.clear();
        classDependencies.clear();
        Files.walk(folder)
            .filter(p -> p.toString().endsWith(".class"))
            .forEach(p -> {
                try {
                    ClassNode cn = parseClass(Files.readAllBytes(p));
                    analyzeClass(cn);
                } catch (Exception e) {
                    System.err.println("Failed to parse: " + p);
                }
            });
        buildEdges();
        layoutNodes();
        render();
    }
    public void analyzeZip(Path zipFile) throws IOException {
        nodes.clear();
        edges.clear();
        nodeMap.clear();
        classDependencies.clear();
        try (ZipInputStream zis = new ZipInputStream(Files.newInputStream(zipFile))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (entry.getName().endsWith(".class") && !entry.isDirectory()) {
                    try {
                        byte[] bytes = zis.readAllBytes();
                        ClassNode cn = parseClass(bytes);
                        analyzeClass(cn);
                    } catch (Exception e) {
                        System.err.println("Failed to parse: " + entry.getName());
                    }
                }
            }
        }
        buildEdges();
        layoutNodes();
        render();
    }
    private ClassNode parseClass(byte[] bytes) throws IOException {
        int majorVersion = ((bytes[6] & 0xFF) << 8) | (bytes[7] & 0xFF);
        if (majorVersion > 65) {
            bytes[6] = 0;
            bytes[7] = 65;
        }
        ClassReader reader = new ClassReader(bytes);
        ClassNode cn = new ClassNode();
        reader.accept(cn, 0);
        return cn;
    }
    private void analyzeClass(ClassNode classNode) {
        String className = classNode.name.replace('/', '.');
        if (className.startsWith("java.") || className.startsWith("javax.") || 
            className.startsWith("sun.") || className.startsWith("jdk.")) {
            return;
        }
        if (!nodeMap.containsKey(className)) {
            GraphNode node = new GraphNode(className, 0, 0, Color.web("#00c6ff"));
            nodes.add(node);
            nodeMap.put(className, node);
        }
        Set<String> deps = new HashSet<>();
        if (classNode.fields != null) {
            for (FieldNode field : classNode.fields) {
                String type = extractType(field.desc);
                if (type != null && !type.equals(className) && !isJavaType(type)) {
                    deps.add(type);
                }
            }
        }
        for (MethodNode method : classNode.methods) {
            String returnType = extractType(method.desc.substring(method.desc.lastIndexOf(')') + 1));
            if (returnType != null && !returnType.equals(className) && !isJavaType(returnType)) {
                deps.add(returnType);
            }
        }
        if (classNode.superName != null && !classNode.superName.equals("java/lang/Object")) {
            String superName = classNode.superName.replace('/', '.');
            if (!isJavaType(superName)) {
                deps.add(superName);
            }
        }
        if (classNode.interfaces != null) {
            for (String iface : classNode.interfaces) {
                String ifaceName = iface.replace('/', '.');
                if (!isJavaType(ifaceName)) {
                    deps.add(ifaceName);
                }
            }
        }
        classDependencies.put(className, deps);
    }
    private boolean isJavaType(String type) {
        return type.startsWith("java.") || type.startsWith("javax.") || 
               type.startsWith("sun.") || type.startsWith("jdk.");
    }
    private void buildEdges() {
        for (Map.Entry<String, Set<String>> entry : classDependencies.entrySet()) {
            GraphNode fromNode = nodeMap.get(entry.getKey());
            if (fromNode == null) continue;
            for (String dep : entry.getValue()) {
                GraphNode toNode = nodeMap.get(dep);
                if (toNode != null) {
                    edges.add(new GraphEdge(fromNode, toNode));
                }
            }
        }
    }
    private void layoutNodes() {
        int count = nodes.size();
        if (count == 0) return;
        double size = Math.max(800, Math.sqrt(count) * 150);
        canvasWidth = size;
        canvasHeight = size;
        canvas.setWidth(canvasWidth);
        canvas.setHeight(canvasHeight);
        if (count <= 20) {
            double centerX = canvasWidth / 2;
            double centerY = canvasHeight / 2;
            double radius = Math.min(canvasWidth, canvasHeight) / 2.5;
            for (int i = 0; i < count; i++) {
                double angle = (2 * Math.PI * i) / count;
                nodes.get(i).x = centerX + radius * Math.cos(angle);
                nodes.get(i).y = centerY + radius * Math.sin(angle);
            }
        } else {
            int cols = (int) Math.ceil(Math.sqrt(count));
            double spacing = 100;
            for (int i = 0; i < count; i++) {
                nodes.get(i).x = 80 + (i % cols) * spacing;
                nodes.get(i).y = 80 + (i / cols) * spacing;
            }
        }
    }
    private String extractType(String desc) {
        if (desc == null) return null;
        if (desc.startsWith("L") && desc.endsWith(";")) {
            return desc.substring(1, desc.length() - 1).replace('/', '.');
        }
        if (desc.startsWith("[L") && desc.endsWith(";")) {
            return desc.substring(2, desc.length() - 1).replace('/', '.');
        }
        return null;
    }
    private void render() {
        GraphicsContext gc = canvas.getGraphicsContext2D();
        gc.clearRect(0, 0, canvasWidth, canvasHeight);
        gc.setFill(Color.web("#1a1a2e"));
        gc.fillRect(0, 0, canvasWidth, canvasHeight);
        for (GraphEdge edge : edges) {
            boolean isHighlighted = edge.from == hoveredNode || edge.to == hoveredNode;
            gc.setStroke(isHighlighted ? Color.web("#00ff88") : Color.web("#444466"));
            gc.setLineWidth(isHighlighted ? 3 : 1.5);
            gc.strokeLine(edge.from.x, edge.from.y, edge.to.x, edge.to.y);
            if (isHighlighted) {
                drawArrow(gc, edge.from.x, edge.from.y, edge.to.x, edge.to.y);
            }
        }
        for (GraphNode node : nodes) {
            boolean isHovered = node == hoveredNode;
            double radius = isHovered ? 14 : 10;
            if (isHovered) {
                gc.setFill(Color.web("#00ff88", 0.3));
                gc.fillOval(node.x - 20, node.y - 20, 40, 40);
            }
            gc.setFill(isHovered ? Color.web("#00ff88") : node.color);
            gc.fillOval(node.x - radius, node.y - radius, radius * 2, radius * 2);
            gc.setStroke(Color.WHITE);
            gc.setLineWidth(1);
            gc.strokeOval(node.x - radius, node.y - radius, radius * 2, radius * 2);
            gc.setFill(Color.WHITE);
            gc.setFont(Font.font("Consolas", isHovered ? 13 : 10));
            String shortName = node.label.contains(".") ? 
                node.label.substring(node.label.lastIndexOf('.') + 1) : node.label;
            gc.fillText(shortName, node.x - shortName.length() * 3, node.y + radius + 15);
        }
        if (hoveredNode != null) {
            gc.setFill(Color.web("#222244", 0.9));
            gc.fillRoundRect(hoveredNode.x + 20, hoveredNode.y - 30, 
                hoveredNode.label.length() * 7 + 10, 20, 5, 5);
            gc.setFill(Color.WHITE);
            gc.setFont(Font.font("Consolas", 11));
            gc.fillText(hoveredNode.label, hoveredNode.x + 25, hoveredNode.y - 15);
        }
    }
    private void drawArrow(GraphicsContext gc, double x1, double y1, double x2, double y2) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double len = Math.sqrt(dx * dx + dy * dy);
        double unitX = dx / len;
        double unitY = dy / len;
        double arrowX = x1 + dx * 0.7;
        double arrowY = y1 + dy * 0.7;
        double arrowSize = 8;
        double perpX = -unitY;
        double perpY = unitX;
        gc.setFill(Color.web("#00ff88"));
        gc.fillPolygon(
            new double[]{arrowX, arrowX - arrowSize * unitX + arrowSize * perpX / 2, 
                        arrowX - arrowSize * unitX - arrowSize * perpX / 2},
            new double[]{arrowY, arrowY - arrowSize * unitY + arrowSize * perpY / 2, 
                        arrowY - arrowSize * unitY - arrowSize * perpY / 2},
            3
        );
    }
    private static class GraphNode {
        String label;
        double x, y;
        Color color;
        GraphNode(String label, double x, double y, Color color) {
            this.label = label;
            this.x = x;
            this.y = y;
            this.color = color;
        }
    }
    private static class GraphEdge {
        GraphNode from, to;
        GraphEdge(GraphNode from, GraphNode to) {
            this.from = from;
            this.to = to;
        }
    }
}
