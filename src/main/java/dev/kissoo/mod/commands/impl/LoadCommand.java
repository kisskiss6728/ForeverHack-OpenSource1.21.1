package dev.kissoo.mod.commands.impl;

import dev.kissoo.Forever;
import dev.kissoo.core.Manager;
import dev.kissoo.core.impl.ConfigManager;
import dev.kissoo.mod.commands.Command;
import dev.kissoo.mod.modules.impl.client.Fonts;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class LoadCommand extends Command {
   public LoadCommand() {
      super("load", "[binds/module/all/cloud/list/clone] <config>");
   }

   @Override
   public void runCommand(String[] parameters) {
      if (parameters.length == 0) {
         this.sendUsage();
         return;
      }

      String firstArg = parameters[0].toLowerCase();

      if (firstArg.equals("list")) {
         this.sendChatMessage("§7Cloud configs were removed in this open-source build.");
         return;
      }

      if (firstArg.equals("clone")) {
         this.sendChatMessage("§7Cloud configs were removed in this open-source build.");
         return;
      }

 else if (firstArg.equals("binds")) {
         if (parameters.length < 2) {
            this.sendUsage();
            return;
         }
         String name = parameters[1];
         File targetFile = Manager.getFile("cfg" + File.separator + "Binds" + File.separator + name + ".cfg");

         if (!targetFile.exists()) {
            this.sendChatMessage("§4Bind config not found: §f" + name);
            return;
         }

         this.sendChatMessage("§fLoading bind config: §b" + name);

         File savedOptions = ConfigManager.options;
         try {
            ConfigManager.options = targetFile;
            ConfigManager tempConfig = new ConfigManager();
            tempConfig.loadBinds();
         } finally {
            ConfigManager.options = savedOptions;
         }

         Forever.save();
         this.sendChatMessage("§aBind config loaded: §f" + name);

      } else if (firstArg.equals("module")) {
         if (parameters.length < 2) {
            this.sendUsage();
            return;
         }
         String name = parameters[1];
         File targetFile = Manager.getFile("cfg" + File.separator + "Modules" + File.separator + name + ".cfg");

         if (!targetFile.exists()) {
            this.sendChatMessage("§4Module config not found: §f" + name);
            return;
         }

         this.sendChatMessage("§fLoading module config: §b" + name);

         File savedOptions = ConfigManager.options;
         try {
            ConfigManager.options = targetFile;
            ConfigManager tempConfig = new ConfigManager();
            tempConfig.loadModules();
         } finally {
            ConfigManager.options = savedOptions;
         }

         Forever.save();
         Fonts.INSTANCE.refresh();
         this.sendChatMessage("§aModule config loaded: §f" + name);

      } else if (firstArg.equals("all")) {
         if (parameters.length < 2) {
            this.sendUsage();
            return;
         }
         String name = parameters[1];
         File targetFile = Manager.getFile("cfg" + File.separator + "All" + File.separator + name + ".cfg");

         if (!targetFile.exists()) {
            this.sendChatMessage("§4Config not found: §f" + name);
            return;
         }

         this.sendChatMessage("§fLoading config: §b" + name);

         File savedOptions = ConfigManager.options;
         try {
            ConfigManager.options = targetFile;
            Forever.CONFIG = new ConfigManager();
            Forever.CONFIG.load();
         } finally {
            ConfigManager.options = savedOptions;
         }

         Forever.save();
         Fonts.INSTANCE.refresh();
         this.sendChatMessage("§aConfig loaded: §f" + name);

      } else {
         this.sendUsage();
      }
   }

   @Override
   public String[] getAutocorrect(int count, List<String> seperated) {
      if (count == 1) {
         return new String[]{"binds", "module", "all", "cloud", "list", "clone"};
      }

      if (count == 2) {
         if (seperated.size() < 2) {
            return null;
         }
         String sub = seperated.get(1).toLowerCase();
         switch (sub) {
            case "binds":  return listConfigs("Binds");
            case "module": return listConfigs("Modules");
            case "all":    return listConfigs("All");
            default:       return null;
         }
      }

      return null;
   }
   private static String extractJsonString(String json, String key) {
      String marker = "\"" + key + "\"";
      int idx = json.indexOf(marker);
      if (idx < 0) return "";
      int colon = json.indexOf(':', idx + marker.length());
      if (colon < 0) return "";
      int start = json.indexOf('"', colon + 1);
      if (start < 0) return "";
      StringBuilder sb = new StringBuilder();
      boolean esc = false;
      for (int i = start + 1; i < json.length(); i++) {
         char c = json.charAt(i);
         if (esc) {
            sb.append(c == 'n' ? '\n' : c == 'r' ? '\r' : c == 't' ? '\t' : c);
            esc = false;
         } else if (c == '\\') {
            esc = true;
         } else if (c == '"') {
            break;
         } else {
            sb.append(c);
         }
      }
      return sb.toString();
   }

   private String[] listConfigs(String subDir) {
      File folder;
      if (subDir.isEmpty()) {
         folder = Manager.getFile("cfg");
      } else {
         folder = Manager.getFile("cfg" + File.separator + subDir);
      }

      if (!folder.exists() || !folder.isDirectory()) {
         return null;
      }

      File[] files = folder.listFiles((dir, name) -> name.endsWith(".cfg"));
      if (files == null || files.length == 0) {
         return null;
      }

      String[] result = new String[files.length];
      for (int i = 0; i < files.length; i++) {
         String fileName = files[i].getName();
         result[i] = fileName.substring(0, fileName.length() - 4);
      }
      return result;
   }

   private String[] mergeArrays(String[]... arrays) {
      int totalLen = 0;
      for (String[] arr : arrays) {
         if (arr != null) totalLen += arr.length;
      }
      if (totalLen == 0) return null;

      String[] result = new String[totalLen];
      int idx = 0;
      for (String[] arr : arrays) {
         if (arr != null) {
            for (String s : arr) {
               result[idx++] = s;
            }
         }
      }
      return result;
   }
}
