package com.aidecompiler.export;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
public class ProjectExporter {
    public enum BuildTool {
        MAVEN, GRADLE
    }
    public void export(Path outputDir, Map<String, String> sources, BuildTool buildTool) throws IOException {
        Path srcDir = outputDir.resolve("src/main/java");
        Files.createDirectories(srcDir);
        for (Map.Entry<String, String> entry : sources.entrySet()) {
            String className = entry.getKey();
            String sourceCode = entry.getValue();
            String relativePath = className.replace('.', '/') + ".java";
            Path filePath = srcDir.resolve(relativePath);
            Files.createDirectories(filePath.getParent());
            Files.writeString(filePath, sourceCode, StandardCharsets.UTF_8);
            System.out.println("[Export] Written: " + filePath);
        }
        if (buildTool == BuildTool.MAVEN) {
            generatePomXml(outputDir);
        } else {
            generateBuildGradle(outputDir);
        }
        System.out.println("[Export] Project exported to: " + outputDir);
    }
    private void generatePomXml(Path outputDir) throws IOException {
        String pom = """
            <?xml version="1.0" encoding="UTF-8"?>
            <project xmlns="http://maven.apache.org/POM/4.0.0"
                     xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                     xsi:schemaLocation="http://maven.apache.org/POM/4.0.0
                     http://maven.apache.org/xsd/maven-4.0.0.xsd">
                <modelVersion>4.0.0</modelVersion>
                <groupId>com.decompiled</groupId>
                <artifactId>decompiled-project</artifactId>
                <version>1.0-SNAPSHOT</version>
                <packaging>jar</packaging>
                <properties>
                    <maven.compiler.source>17</maven.compiler.source>
                    <maven.compiler.target>17</maven.compiler.target>
                    <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
                </properties>
            </project>
            """;
        Files.writeString(outputDir.resolve("pom.xml"), pom, StandardCharsets.UTF_8);
    }
    private void generateBuildGradle(Path outputDir) throws IOException {
        String gradle = """
            plugins {
                id 'java'
            }
            group = 'com.decompiled'
            version = '1.0-SNAPSHOT'
            repositories {
                mavenCentral()
            }
            java {
                sourceCompatibility = JavaVersion.VERSION_17
                targetCompatibility = JavaVersion.VERSION_17
            }
            """;
        Files.writeString(outputDir.resolve("build.gradle"), gradle, StandardCharsets.UTF_8);
        Files.writeString(outputDir.resolve("settings.gradle"), 
            "rootProject.name = 'decompiled-project'\n", StandardCharsets.UTF_8);
    }
}
