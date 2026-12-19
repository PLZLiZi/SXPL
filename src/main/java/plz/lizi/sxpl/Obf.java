package plz.lizi.sxpl;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TableSwitchInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

public class Obf {
	public static final int KINDS = 10;
	public static final int CHAR_KEY_MAX = 0xFFFF;
	public static final int TEXT_RETRIES = 8;
	public static final int NAME_MIN = 20;
	public static final int NAME_RANGE = 20;
	public static final boolean RENAME = true;
	public static final boolean STRINGS = true;
	public static final boolean NUMBERS = true;
	public static final boolean ARRAYS = true;
	public static final String[] READABLE = { "DISCLAIMER", "README", "WARN" };
	public static final java.util.Set<String> KEEP = java.util.Set.of("get", "classes", "load");
	private static final Set<Integer> USED_INT = new HashSet<>();
	private static final Set<Long> USED_LONG = new HashSet<>();
	private static final Set<String> USED_TEXT = new HashSet<>();
	private static ClassNode CN;
	private static List<MethodNode> GEN;
	private static Random RND;

	public static byte[] obf(byte[] src) {
		ClassNode cn = new ClassNode();
		new ClassReader(src).accept(cn, ClassReader.EXPAND_FRAMES);
		Random rnd = new Random();
		Set<String> own = new HashSet<>();
		List<MethodNode> generated = new ArrayList<>();
		USED_INT.clear();
		USED_LONG.clear();
		USED_TEXT.clear();
		CN = cn;
		GEN = generated;
		RND = rnd;
		int[] counts = new int[4];
		if (RENAME)
			rename(cn, rnd, counts);
		if (STRINGS) {
			deconcat(cn);
			obfStrings(cn, own, rnd, generated, counts);
		}
		if (NUMBERS)
			obfNumbers(cn, own, counts);
		if (ARRAYS)
			obfArrays(cn, own, counts);
		cn.methods.addAll(generated);
		System.out.println("Obfuscated " + counts[3] + " members, encrypted " + counts[0] + " strings, " + counts[1] + " numbers and " + counts[2] + " array elements.");
		return write(cn);
	}

	private static void rename(ClassNode cn, Random rnd, int[] counts) {
		Map<String, String> fields = new HashMap<>();
		Map<String, String> methods = new HashMap<>();
		for (FieldNode f : cn.fields) {
			String name = memberName(rnd, cn, fields.values());
			fields.put(f.name, name);
			counts[3]++;
		}
		Set<String> pinned = new HashSet<>();
		for (MethodNode m : cn.methods) {
			if (m.instructions == null)
				continue;
			for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
				if (!(insn instanceof InvokeDynamicInsnNode))
					continue;
				InvokeDynamicInsnNode dyn = (InvokeDynamicInsnNode) insn;
				pin(dyn.bsm, cn, pinned);
				for (Object arg : dyn.bsmArgs)
					if (arg instanceof Handle)
						pin((Handle) arg, cn, pinned);
			}
		}
		for (MethodNode m : cn.methods) {
			if (m.name.equals("<init>") || m.name.equals("<clinit>") || KEEP.contains(m.name) || pinned.contains(m.name + m.desc))
				continue;
			String name = memberName(rnd, cn, methods.values());
			methods.put(m.name + m.desc, name);
			counts[3]++;
		}
		for (MethodNode m : cn.methods) {
			if (m.instructions == null)
				continue;
			for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
				if (insn instanceof FieldInsnNode) {
					FieldInsnNode fi = (FieldInsnNode) insn;
					if (fi.owner.equals(cn.name) && fields.containsKey(fi.name))
						fi.name = fields.get(fi.name);
				} else if (insn instanceof MethodInsnNode) {
					MethodInsnNode mi = (MethodInsnNode) insn;
					String renamed = methods.get(mi.name + mi.desc);
					if (mi.owner.equals(cn.name) && renamed != null)
						mi.name = renamed;
				}
			}
		}
		for (FieldNode f : cn.fields)
			f.name = fields.get(f.name);
		for (MethodNode m : cn.methods) {
			String renamed = methods.get(m.name + m.desc);
			if (renamed != null)
				m.name = renamed;
		}
	}

	private static void pin(Handle handle, ClassNode cn, Set<String> pinned) {
		if (handle != null && handle.getOwner().equals(cn.name))
			pinned.add(handle.getName() + handle.getDesc());
	}

	private static String memberName(Random rnd, ClassNode cn, Collection<String> pending) {
		outer: for (;;) {
			String s = randomName(rnd);
			for (FieldNode f : cn.fields)
				if (f.name.equals(s))
					continue outer;
			for (MethodNode m : cn.methods)
				if (m.name.equals(s))
					continue outer;
			for (String p : pending)
				if (p.equals(s))
					continue outer;
			return s;
		}
	}

	public static byte[] junk(byte[] src) {
		ClassNode cn = new ClassNode();
		new ClassReader(src).accept(cn, 0);
		for (FieldNode f : cn.fields)
			f.value = null;
		List<MethodNode> methods = new ArrayList<>();
		for (MethodNode m : cn.methods) {
			if (m.name.equals("<init>") || m.name.equals("<clinit>"))
				continue;
			m.access = (m.access & ~Opcodes.ACC_ABSTRACT) | Opcodes.ACC_NATIVE;
			m.instructions = new InsnList();
			m.tryCatchBlocks = new ArrayList<>();
			m.localVariables = null;
			m.maxStack = 0;
			m.maxLocals = 0;
			methods.add(m);
		}
		cn.methods = methods;
		return write(cn);
	}

	private static byte[] write(ClassNode cn) {
		ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
		cn.accept(cw);
		return cw.toByteArray();
	}

	private static void deconcat(ClassNode cn) {
		for (MethodNode m : cn.methods) {
			if (m.instructions == null)
				continue;
			int nextSlot = m.maxLocals;
			for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null;) {
				AbstractInsnNode next = insn.getNext();
				if (!(insn instanceof InvokeDynamicInsnNode)) {
					insn = next;
					continue;
				}
				InvokeDynamicInsnNode dyn = (InvokeDynamicInsnNode) insn;
				if (!dyn.bsm.getOwner().equals("java/lang/invoke/StringConcatFactory")) {
					insn = next;
					continue;
				}
				boolean constants = dyn.bsm.getName().equals("makeConcatWithConstants");
				if (!constants && !dyn.bsm.getName().equals("makeConcat")) {
					insn = next;
					continue;
				}
				Type ret = Type.getReturnType(dyn.desc);
				if (ret.getSort() != Type.OBJECT || !ret.getInternalName().equals("java/lang/String")) {
					insn = next;
					continue;
				}
				Type[] params = Type.getArgumentTypes(dyn.desc);
				InsnList code = new InsnList();
				int[] slots = new int[params.length];
				for (int i = params.length - 1; i >= 0; i--) {
					slots[i] = nextSlot;
					code.add(new VarInsnNode(params[i].getOpcode(Opcodes.ISTORE), nextSlot));
					nextSlot += params[i].getSize();
				}
				code.add(new TypeInsnNode(Opcodes.NEW, "java/lang/StringBuilder"));
				code.add(new InsnNode(Opcodes.DUP));
				code.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/StringBuilder", "<init>", "()V", false));
				if (constants) {
					String recipe = (String) dyn.bsmArgs[0];
					int arg = 0;
					int cst = 1;
					StringBuilder text = new StringBuilder();
					for (int i = 0; i < recipe.length(); i++) {
						char c = recipe.charAt(i);
						if (c != '\u0001' && c != '\u0002') {
							text.append(c);
							continue;
						}
						if (text.length() > 0) {
							appendText(code, text.toString());
							text.setLength(0);
						}
						if (c == '\u0001') {
							appendArg(code, slots[arg], params[arg]);
							arg++;
						} else if (cst < dyn.bsmArgs.length) {
							appendConst(code, dyn.bsmArgs[cst++]);
						}
					}
					if (text.length() > 0)
						appendText(code, text.toString());
				} else {
					for (int i = 0; i < params.length; i++)
						appendArg(code, slots[i], params[i]);
				}
				code.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "toString", "()Ljava/lang/String;", false));
				m.instructions.insertBefore(dyn, code);
				m.instructions.remove(dyn);
				insn = next;
			}
		}
	}

	private static void appendText(InsnList code, String text) {
		code.add(new LdcInsnNode(text));
		append(code, "(Ljava/lang/String;)Ljava/lang/StringBuilder;");
	}

	private static void appendArg(InsnList code, int slot, Type type) {
		code.add(new VarInsnNode(type.getOpcode(Opcodes.ILOAD), slot));
		appendType(code, type);
	}

	private static void appendType(InsnList code, Type type) {
		switch (type.getSort()) {
			case Type.BOOLEAN:
				append(code, "(Z)Ljava/lang/StringBuilder;");
				break;
			case Type.CHAR:
				append(code, "(C)Ljava/lang/StringBuilder;");
				break;
			case Type.BYTE:
			case Type.SHORT:
			case Type.INT:
				append(code, "(I)Ljava/lang/StringBuilder;");
				break;
			case Type.LONG:
				append(code, "(J)Ljava/lang/StringBuilder;");
				break;
			case Type.FLOAT:
				append(code, "(F)Ljava/lang/StringBuilder;");
				break;
			case Type.DOUBLE:
				append(code, "(D)Ljava/lang/StringBuilder;");
				break;
			case Type.ARRAY:
				append(code, "(Ljava/lang/Object;)Ljava/lang/StringBuilder;");
				break;
			default:
				append(code, "Ljava/lang/String;".equals(type.getDescriptor()) ? "(Ljava/lang/String;)Ljava/lang/StringBuilder;" : "(Ljava/lang/Object;)Ljava/lang/StringBuilder;");
				break;
		}
	}

	private static void appendConst(InsnList code, Object cst) {
		if (cst instanceof Character) {
			code.add(new LdcInsnNode(Integer.valueOf(((Character) cst).charValue())));
			append(code, "(C)Ljava/lang/StringBuilder;");
		} else if (cst instanceof Boolean) {
			code.add(new InsnNode(((Boolean) cst).booleanValue() ? Opcodes.ICONST_1 : Opcodes.ICONST_0));
			append(code, "(Z)Ljava/lang/StringBuilder;");
		} else if (cst instanceof Byte || cst instanceof Short) {
			code.add(new LdcInsnNode(Integer.valueOf(((Number) cst).intValue())));
			append(code, "(I)Ljava/lang/StringBuilder;");
		} else if (cst instanceof Integer) {
			code.add(new LdcInsnNode(cst));
			append(code, "(I)Ljava/lang/StringBuilder;");
		} else if (cst instanceof Long) {
			code.add(new LdcInsnNode(cst));
			append(code, "(J)Ljava/lang/StringBuilder;");
		} else if (cst instanceof Float) {
			code.add(new LdcInsnNode(cst));
			append(code, "(F)Ljava/lang/StringBuilder;");
		} else if (cst instanceof Double) {
			code.add(new LdcInsnNode(cst));
			append(code, "(D)Ljava/lang/StringBuilder;");
		} else if (cst instanceof String) {
			code.add(new LdcInsnNode(cst));
			append(code, "(Ljava/lang/String;)Ljava/lang/StringBuilder;");
		} else {
			code.add(new LdcInsnNode(cst));
			append(code, "(Ljava/lang/Object;)Ljava/lang/StringBuilder;");
		}
	}

	private static void append(InsnList code, String desc) {
		code.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "append", desc, false));
	}

	@SuppressWarnings("unchecked")
	private static void obfStrings(ClassNode cn, Set<String> own, Random rnd, List<MethodNode> generated, int[] counts) {
		List<Object[]> hits = new ArrayList<>();
		for (MethodNode m : cn.methods) {
			if (own.contains(m.name) || m.instructions == null)
				continue;
			for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext())
				if (insn instanceof LdcInsnNode && ((LdcInsnNode) insn).cst instanceof String)
					hits.add(new Object[] { m, insn, null, ((LdcInsnNode) insn).cst });
		}
		for (FieldNode f : cn.fields) {
			if (!(f.value instanceof String) || readable(f.name))
				continue;
			String plain = (String) f.value;
			f.value = null;
			hits.add(new Object[] { null, null, f, plain });
		}
		if (hits.isEmpty())
			return;
		List<Object[]> units = new ArrayList<>();
		int total = 0;
		for (Object[] hit : hits) {
			Object[] unit = recipe((String) hit[3], rnd);
			units.add(unit);
			total += ((Integer) unit[2]).intValue();
		}
		int groups = Math.max(1, (total + 2) / 5);
		if (groups > units.size())
			groups = units.size();
		int base = units.size() / groups;
		int extra = units.size() % groups;
		String[] methodNames = new String[groups];
		int[] groupIndex = new int[units.size()];
		int[] caseIndex = new int[units.size()];
		int pos = 0;
		for (int g = 0; g < groups; g++) {
			int size = base + (g < extra ? 1 : 0);
			List<List<int[]>> cases = new ArrayList<>();
			for (int k = 0; k < size; k++) {
				groupIndex[pos] = g;
				caseIndex[pos] = k;
				cases.add((List<int[]>) units.get(pos)[1]);
				pos++;
			}
			methodNames[g] = methodName(rnd, cn, generated);
			generated.add(groupDecryptor(cn.name, methodNames[g], cases));
		}
		MethodNode clinit = null;
		for (int i = 0; i < units.size(); i++) {
			Object[] hit = hits.get(i);
			String enc = (String) units.get(i)[0];
			InsnList rep = new InsnList();
			rep.add(new TypeInsnNode(Opcodes.NEW, "java/lang/String"));
			rep.add(new InsnNode(Opcodes.DUP));
			rep.add(new LdcInsnNode(enc));
			rep.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/String", "toCharArray", "()[C", false));
			rep.add(intConst(caseIndex[i]));
			rep.add(new MethodInsnNode(Opcodes.INVOKESTATIC, cn.name, methodNames[groupIndex[i]], "([CI)[C", false));
			rep.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/String", "<init>", "([C)V", false));
			if (hit[2] != null) {
				if (clinit == null)
					clinit = clinitOf(cn);
				FieldNode f = (FieldNode) hit[2];
				rep.add(new FieldInsnNode(Opcodes.PUTSTATIC, cn.name, f.name, f.desc));
				clinit.instructions.insert(rep);
			} else {
				MethodNode m = (MethodNode) hit[0];
				LdcInsnNode ldc = (LdcInsnNode) hit[1];
				m.instructions.insert(ldc, rep);
				m.instructions.remove(ldc);
			}
			counts[0]++;
		}
	}

	private static boolean readable(String field) {
		String name = field.toUpperCase();
		for (String key : READABLE)
			if (name.contains(key))
				return true;
		return false;
	}

	private static void obfNumbers(ClassNode cn, Set<String> own, int[] counts) {
		List<Object[]> hits = new ArrayList<>();
		for (MethodNode m : cn.methods) {
			if (own.contains(m.name) || m.instructions == null)
				continue;
			for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
				if (!(insn instanceof LdcInsnNode))
					continue;
				Object cst = ((LdcInsnNode) insn).cst;
				if (cst instanceof Integer || cst instanceof Long || cst instanceof Float || cst instanceof Double)
					hits.add(new Object[] { m, insn });
			}
		}
		for (Object[] hit : hits) {
			MethodNode m = (MethodNode) hit[0];
			LdcInsnNode ldc = (LdcInsnNode) hit[1];
			InsnList rep = number(ldc.cst);
			if (rep == null)
				continue;
			m.instructions.insert(ldc, rep);
			m.instructions.remove(ldc);
			counts[1]++;
		}
		MethodNode clinit = clinitOf(cn);
		for (FieldNode f : cn.fields) {
			if (f.value == null || f.value instanceof String)
				continue;
			InsnList set = number(f.value);
			if (set == null)
				continue;
			f.value = null;
			set.add(new FieldInsnNode(Opcodes.PUTSTATIC, cn.name, f.name, f.desc));
			clinit.instructions.insert(set);
			counts[1]++;
		}
	}

	private static void obfArrays(ClassNode cn, Set<String> own, int[] counts) {
		for (MethodNode m : cn.methods) {
			if (own.contains(m.name) || m.instructions == null)
				continue;
			for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
				Object cst = arrayValue(insn);
				if (cst == null)
					continue;
				AbstractInsnNode value = insn.getPrevious();
				if (value == null || !typeOf(cst).equals(elementOf(insn.getOpcode())))
					continue;
				if (value instanceof LdcInsnNode && ((LdcInsnNode) value).cst instanceof String)
					continue;
				InsnList rep = number(cst);
				if (rep == null)
					continue;
				m.instructions.insert(value, rep);
				m.instructions.remove(value);
				counts[2]++;
			}
		}
	}

	private static Object arrayValue(AbstractInsnNode insn) {
		AbstractInsnNode value = insn.getPrevious();
		if (value == null)
			return null;
		if (value instanceof LdcInsnNode) {
			Object cst = ((LdcInsnNode) value).cst;
			return cst instanceof Integer || cst instanceof Long || cst instanceof Float || cst instanceof Double ? cst : null;
		}
		if (value instanceof IntInsnNode) {
			int op = value.getOpcode();
			return op == Opcodes.BIPUSH || op == Opcodes.SIPUSH ? Integer.valueOf(((IntInsnNode) value).operand) : null;
		}
		if (value.getOpcode() >= Opcodes.ICONST_M1 && value.getOpcode() <= Opcodes.ICONST_5)
			return Integer.valueOf(value.getOpcode() - Opcodes.ICONST_0);
		if (value.getOpcode() == Opcodes.LCONST_0 || value.getOpcode() == Opcodes.LCONST_1)
			return Long.valueOf(value.getOpcode() - Opcodes.LCONST_0);
		if (value.getOpcode() >= Opcodes.FCONST_0 && value.getOpcode() <= Opcodes.FCONST_2)
			return Float.valueOf(value.getOpcode() - Opcodes.FCONST_0);
		if (value.getOpcode() == Opcodes.DCONST_0 || value.getOpcode() == Opcodes.DCONST_1)
			return Double.valueOf(value.getOpcode() - Opcodes.DCONST_0);
		return null;
	}

	private static String elementOf(int opcode) {
		switch (opcode) {
			case Opcodes.LASTORE:
				return "J";
			case Opcodes.FASTORE:
				return "F";
			case Opcodes.DASTORE:
				return "D";
			case Opcodes.IASTORE:
			case Opcodes.BASTORE:
			case Opcodes.SASTORE:
			case Opcodes.CASTORE:
				return "I";
			default:
				return "";
		}
	}

	private static String typeOf(Object cst) {
		if (cst instanceof Integer)
			return "I";
		if (cst instanceof Long)
			return "J";
		if (cst instanceof Float)
			return "F";
		return "D";
	}

	private static InsnList number(Object cst) {
		if (!(cst instanceof Integer || cst instanceof Long || cst instanceof Float || cst instanceof Double))
			return null;
		String name = methodName(RND, CN, GEN);
		InsnList il = new InsnList();
		int ops = 1 + RND.nextInt(3);
		if (cst instanceof Integer) {
			int plain = ((Integer) cst).intValue();
			int[] kinds = new int[ops];
			int[] keys = new int[ops];
			int cipher;
			for (;;) {
				for (int i = 0; i < ops; i++) {
					kinds[i] = RND.nextBoolean() ? 0 : 1;
					keys[i] = freshInt(RND);
				}
				cipher = plain;
				for (int i = ops - 1; i >= 0; i--)
					cipher = kinds[i] == 0 ? cipher ^ keys[i] : cipher - keys[i];
				if (cipher != 0 && USED_INT.add(Integer.valueOf(cipher)))
					break;
			}
			GEN.add(numberDecryptor(name, "I", kinds, keys, null));
			il.add(new LdcInsnNode(Integer.valueOf(cipher)));
			il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, CN.name, name, "(I)I", false));
		} else if (cst instanceof Long) {
			long plain = ((Long) cst).longValue();
			int[] kinds = new int[ops];
			long[] keys = new long[ops];
			long cipher;
			for (;;) {
				for (int i = 0; i < ops; i++) {
					kinds[i] = RND.nextBoolean() ? 0 : 1;
					keys[i] = freshLong(RND);
				}
				cipher = plain;
				for (int i = ops - 1; i >= 0; i--)
					cipher = kinds[i] == 0 ? cipher ^ keys[i] : cipher - keys[i];
				if (cipher != 0L && USED_LONG.add(Long.valueOf(cipher)))
					break;
			}
			GEN.add(numberDecryptor(name, "J", kinds, null, keys));
			il.add(new LdcInsnNode(Long.valueOf(cipher)));
			il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, CN.name, name, "(J)J", false));
		} else if (cst instanceof Float) {
			int plain = Float.floatToRawIntBits(((Float) cst).floatValue());
			int[] kinds = new int[ops];
			int[] keys = new int[ops];
			int cipher;
			for (;;) {
				for (int i = 0; i < ops; i++) {
					kinds[i] = RND.nextBoolean() ? 0 : 1;
					keys[i] = freshInt(RND);
				}
				cipher = plain;
				for (int i = ops - 1; i >= 0; i--)
					cipher = kinds[i] == 0 ? cipher ^ keys[i] : cipher - keys[i];
				if (cipher != 0 && USED_INT.add(Integer.valueOf(cipher)))
					break;
			}
			GEN.add(numberDecryptor(name, "F", kinds, keys, null));
			il.add(new LdcInsnNode(Integer.valueOf(cipher)));
			il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, CN.name, name, "(I)F", false));
		} else {
			long plain = Double.doubleToRawLongBits(((Double) cst).doubleValue());
			int[] kinds = new int[ops];
			long[] keys = new long[ops];
			long cipher;
			for (;;) {
				for (int i = 0; i < ops; i++) {
					kinds[i] = RND.nextBoolean() ? 0 : 1;
					keys[i] = freshLong(RND);
				}
				cipher = plain;
				for (int i = ops - 1; i >= 0; i--)
					cipher = kinds[i] == 0 ? cipher ^ keys[i] : cipher - keys[i];
				if (cipher != 0L && USED_LONG.add(Long.valueOf(cipher)))
					break;
			}
			GEN.add(numberDecryptor(name, "D", kinds, null, keys));
			il.add(new LdcInsnNode(Long.valueOf(cipher)));
			il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, CN.name, name, "(J)D", false));
		}
		return il;
	}

	private static MethodNode clinitOf(ClassNode cn) {
		for (MethodNode m : cn.methods)
			if (m.name.equals("<clinit>"))
				return m;
		MethodNode clinit = new MethodNode(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
		clinit.instructions.add(new InsnNode(Opcodes.RETURN));
		cn.methods.add(clinit);
		return clinit;
	}

	private static Object[] recipe(String plain, Random rnd) {
		int depth = 1 + rnd.nextInt(2);
		List<List<int[]>> layers = new ArrayList<>();
		String enc;
		for (int attempt = 0;; attempt++) {
			layers.clear();
			for (int layer = 0; layer < depth; layer++) {
				int count = 2 + rnd.nextInt(3);
				List<int[]> steps = new ArrayList<>();
				for (int s = 0; s < count; s++) {
					int kind = rnd.nextInt(KINDS);
					int key = kind == 7 ? 0 : freshCharKey(rnd);
					steps.add(new int[] { kind, key });
				}
				layers.add(steps);
			}
			enc = plain;
			for (int layer = depth - 1; layer >= 0; layer--) {
				List<int[]> steps = layers.get(layer);
				for (int s = steps.size() - 1; s >= 0; s--) {
					int[] step = steps.get(s);
					enc = transform(enc, step[0], step[1]);
				}
			}
			if (attempt > TEXT_RETRIES || USED_TEXT.add(enc))
				break;
		}
		List<int[]> all = new ArrayList<>();
		for (int layer = 0; layer < depth; layer++)
			all.addAll(layers.get(layer));
		return new Object[] { enc, all, Integer.valueOf(depth) };
	}

	private static String transform(String s, int kind, int key) {
		char[] a = s.toCharArray();
		int n = a.length;
		switch (kind) {
			case 0:
				for (int i = 0; i < n / 2; i++) {
					char t = a[i];
					a[i] = a[n - 1 - i];
					a[n - 1 - i] = t;
				}
				break;
			case 1:
				for (int i = 0; i < n / 2; i++) {
					char t = a[i];
					a[i] = a[i + n / 2];
					a[i + n / 2] = t;
				}
				break;
			case 2:
				for (int i = 0; i + 1 < n; i += 2) {
					char t = a[i];
					a[i] = a[i + 1];
					a[i + 1] = t;
				}
				break;
			case 3:
				for (int i = 0; i + 2 < n; i += 3) {
					char t = a[i];
					a[i] = a[i + 2];
					a[i + 2] = t;
				}
				break;
			case 4:
				for (int i = 0; i < n; i++)
					a[i] = (char) (a[i] ^ key);
				break;
			case 5:
				for (int i = 0; i < n; i++)
					a[i] = (char) (a[i] ^ (key + i));
				break;
			case 6:
				for (int i = 0; i < n; i++)
					a[i] = (char) (a[i] ^ (key * (i + 1)));
				break;
			case 7:
				for (int i = 0; i < n; i++)
					a[i] = (char) ~a[i];
				break;
			case 8:
				for (int i = 0; i < n; i++)
					a[i] = (char) (a[i] ^ (key + n));
				break;
			default:
				for (int i = 0; i < n; i++)
					a[i] = (char) (a[i] ^ (key ^ i));
				break;
		}
		return new String(a);
	}

	private static MethodNode groupDecryptor(String owner, String name, List<List<int[]>> cases) {
		MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, name, "([CI)[C", null, null);
		InsnList il = m.instructions;
		int slots = 6 + RND.nextInt(4);
		int nSlot = 2 + RND.nextInt(slots - 1);
		for (int s = 2; s <= slots; s++) {
			il.add(new InsnNode(Opcodes.ICONST_0));
			il.add(new VarInsnNode(Opcodes.ISTORE, s));
		}
		il.add(new VarInsnNode(Opcodes.ALOAD, 0));
		il.add(new InsnNode(Opcodes.ARRAYLENGTH));
		il.add(new VarInsnNode(Opcodes.ISTORE, nSlot));
		Object[] locals = new Object[slots + 1];
		locals[0] = "[C";
		for (int s = 1; s <= slots; s++)
			locals[s] = Opcodes.INTEGER;
		LabelNode ret = new LabelNode();
		LabelNode[] labels = new LabelNode[cases.size()];
		for (int i = 0; i < labels.length; i++)
			labels[i] = new LabelNode();
		il.add(new VarInsnNode(Opcodes.ILOAD, 1));
		il.add(new TableSwitchInsnNode(0, labels.length - 1, ret, labels));
		for (int c = 0; c < cases.size(); c++) {
			il.add(labels[c]);
			il.add(new FrameNode(Opcodes.F_NEW, locals.length, locals, 0, new Object[0]));
			List<int[]> steps = cases.get(c);
			for (int i = 0; i < steps.size(); i++) {
				int[] step = steps.get(i);
				if (step[0] >= 4 && i + 1 < steps.size() && steps.get(i + 1)[0] >= 4 && RND.nextBoolean()) {
					int[] second = steps.get(i + 1);
					mapLoop(il, locals, slots, nSlot, step[0], step[1], second[0], second[1]);
					i++;
				} else if (step[0] >= 4) {
					mapLoop(il, locals, slots, nSlot, step[0], step[1], -1, 0);
				} else {
					swapLoop(il, locals, slots, nSlot, step[0]);
				}
			}
			il.add(new JumpInsnNode(Opcodes.GOTO, ret));
		}
		il.add(ret);
		il.add(new FrameNode(Opcodes.F_NEW, locals.length, locals, 0, new Object[0]));
		il.add(new VarInsnNode(Opcodes.ALOAD, 0));
		il.add(new InsnNode(Opcodes.ARETURN));
		return m;
	}

	private static int pick(int slots, int a, int b) {
		for (;;) {
			int s = 1 + RND.nextInt(slots);
			if (s != a && s != b)
				return s;
		}
	}

	private static void mapLoop(InsnList il, Object[] locals, int slots, int nSlot, int kind, int key, int kind2, int key2) {
		int iSlot = pick(slots, nSlot, -1);
		boolean down = RND.nextBoolean();
		LabelNode loop = new LabelNode(), end = new LabelNode();
		if (down) {
			il.add(new VarInsnNode(Opcodes.ILOAD, nSlot));
			il.add(new InsnNode(Opcodes.ICONST_1));
			il.add(new InsnNode(Opcodes.ISUB));
			il.add(new VarInsnNode(Opcodes.ISTORE, iSlot));
		} else {
			il.add(new InsnNode(Opcodes.ICONST_0));
			il.add(new VarInsnNode(Opcodes.ISTORE, iSlot));
		}
		il.add(loop);
		il.add(new FrameNode(Opcodes.F_NEW, locals.length, locals, 0, new Object[0]));
		il.add(new VarInsnNode(Opcodes.ILOAD, iSlot));
		if (down) {
			il.add(new JumpInsnNode(Opcodes.IFLT, end));
		} else {
			il.add(new VarInsnNode(Opcodes.ILOAD, nSlot));
			il.add(new JumpInsnNode(Opcodes.IF_ICMPGE, end));
		}
		il.add(new VarInsnNode(Opcodes.ALOAD, 0));
		il.add(new VarInsnNode(Opcodes.ILOAD, iSlot));
		il.add(new VarInsnNode(Opcodes.ALOAD, 0));
		il.add(new VarInsnNode(Opcodes.ILOAD, iSlot));
		il.add(new InsnNode(Opcodes.CALOAD));
		mapOp(il, kind, key, iSlot, nSlot);
		if (kind2 >= 0)
			mapOp(il, kind2, key2, iSlot, nSlot);
		il.add(new InsnNode(Opcodes.I2C));
		il.add(new InsnNode(Opcodes.CASTORE));
		junk(il, slots, iSlot, nSlot);
		step(il, iSlot, down ? -1 : 1);
		il.add(new JumpInsnNode(Opcodes.GOTO, loop));
		il.add(end);
		il.add(new FrameNode(Opcodes.F_NEW, locals.length, locals, 0, new Object[0]));
	}

	private static void swapLoop(InsnList il, Object[] locals, int slots, int nSlot, int kind) {
		int iSlot = pick(slots, nSlot, -1);
		int tSlot = pick(slots, nSlot, iSlot);
		LabelNode loop = new LabelNode(), end = new LabelNode();
		il.add(new InsnNode(Opcodes.ICONST_0));
		il.add(new VarInsnNode(Opcodes.ISTORE, iSlot));
		il.add(loop);
		il.add(new FrameNode(Opcodes.F_NEW, locals.length, locals, 0, new Object[0]));
		il.add(new VarInsnNode(Opcodes.ILOAD, iSlot));
		il.add(new VarInsnNode(Opcodes.ILOAD, nSlot));
		if (kind == 0 || kind == 1) {
			il.add(new InsnNode(Opcodes.ICONST_2));
			il.add(new InsnNode(Opcodes.IDIV));
		} else {
			il.add(intConst(kind == 2 ? 1 : 2));
			il.add(new InsnNode(Opcodes.ISUB));
		}
		il.add(new JumpInsnNode(Opcodes.IF_ICMPGE, end));
		il.add(new VarInsnNode(Opcodes.ALOAD, 0));
		il.add(new VarInsnNode(Opcodes.ILOAD, iSlot));
		il.add(new InsnNode(Opcodes.CALOAD));
		il.add(new VarInsnNode(Opcodes.ISTORE, tSlot));
		il.add(new VarInsnNode(Opcodes.ALOAD, 0));
		il.add(new VarInsnNode(Opcodes.ILOAD, iSlot));
		il.add(new VarInsnNode(Opcodes.ALOAD, 0));
		other(il, kind, iSlot, nSlot);
		il.add(new InsnNode(Opcodes.CALOAD));
		il.add(new InsnNode(Opcodes.CASTORE));
		il.add(new VarInsnNode(Opcodes.ALOAD, 0));
		other(il, kind, iSlot, nSlot);
		il.add(new VarInsnNode(Opcodes.ILOAD, tSlot));
		il.add(new InsnNode(Opcodes.CASTORE));
		junk(il, slots, iSlot, nSlot);
		step(il, iSlot, kind == 2 ? 2 : kind == 3 ? 3 : 1);
		il.add(new JumpInsnNode(Opcodes.GOTO, loop));
		il.add(end);
		il.add(new FrameNode(Opcodes.F_NEW, locals.length, locals, 0, new Object[0]));
	}

	private static void other(InsnList il, int kind, int iSlot, int nSlot) {
		if (kind == 0) {
			il.add(new VarInsnNode(Opcodes.ILOAD, nSlot));
			il.add(new InsnNode(Opcodes.ICONST_1));
			il.add(new InsnNode(Opcodes.ISUB));
			il.add(new VarInsnNode(Opcodes.ILOAD, iSlot));
			il.add(new InsnNode(Opcodes.ISUB));
		} else if (kind == 1) {
			il.add(new VarInsnNode(Opcodes.ILOAD, iSlot));
			il.add(new VarInsnNode(Opcodes.ILOAD, nSlot));
			il.add(new InsnNode(Opcodes.ICONST_2));
			il.add(new InsnNode(Opcodes.IDIV));
			il.add(new InsnNode(Opcodes.IADD));
		} else {
			il.add(new VarInsnNode(Opcodes.ILOAD, iSlot));
			il.add(intConst(kind == 2 ? 1 : 2));
			il.add(new InsnNode(Opcodes.IADD));
		}
	}

	private static void mapOp(InsnList il, int kind, int key, int iSlot, int nSlot) {
		int k = key & 0xFFFF;
		if (kind == 4) {
			il.add(intConst(k));
			il.add(new InsnNode(Opcodes.IXOR));
		} else if (kind == 5) {
			il.add(intConst(k));
			il.add(new VarInsnNode(Opcodes.ILOAD, iSlot));
			il.add(new InsnNode(Opcodes.IADD));
			il.add(new InsnNode(Opcodes.IXOR));
		} else if (kind == 6) {
			il.add(intConst(k));
			il.add(new VarInsnNode(Opcodes.ILOAD, iSlot));
			il.add(new InsnNode(Opcodes.ICONST_1));
			il.add(new InsnNode(Opcodes.IADD));
			il.add(new InsnNode(Opcodes.IMUL));
			il.add(new InsnNode(Opcodes.IXOR));
		} else if (kind == 7) {
			il.add(new InsnNode(Opcodes.ICONST_M1));
			il.add(new InsnNode(Opcodes.IXOR));
		} else if (kind == 8) {
			il.add(intConst(k));
			il.add(new VarInsnNode(Opcodes.ILOAD, nSlot));
			il.add(new InsnNode(Opcodes.IADD));
			il.add(new InsnNode(Opcodes.IXOR));
		} else {
			il.add(intConst(k));
			il.add(new VarInsnNode(Opcodes.ILOAD, iSlot));
			il.add(new InsnNode(Opcodes.IXOR));
			il.add(new InsnNode(Opcodes.IXOR));
		}
	}

	private static void junk(InsnList il, int slots, int iSlot, int nSlot) {
		int times = RND.nextInt(3);
		if (times == 0)
			return;
		int jSlot = pick(slots, nSlot, iSlot);
		for (int k = 0; k < times; k++) {
			il.add(new VarInsnNode(Opcodes.ILOAD, jSlot));
			il.add(new LdcInsnNode(Integer.valueOf(RND.nextInt())));
			il.add(new InsnNode(Opcodes.IXOR));
			il.add(new VarInsnNode(Opcodes.ILOAD, iSlot));
			il.add(new LdcInsnNode(Integer.valueOf(RND.nextInt())));
			il.add(new InsnNode(Opcodes.IMUL));
			il.add(new InsnNode(Opcodes.IADD));
			il.add(new VarInsnNode(Opcodes.ISTORE, jSlot));
		}
	}

	private static void step(InsnList il, int slot, int delta) {
		if (RND.nextBoolean()) {
			il.add(new IincInsnNode(slot, delta));
		} else {
			il.add(new VarInsnNode(Opcodes.ILOAD, slot));
			il.add(intConst(delta));
			il.add(new InsnNode(Opcodes.IADD));
			il.add(new VarInsnNode(Opcodes.ISTORE, slot));
		}
	}

	private static MethodNode numberDecryptor(String name, String kind, int[] ops, int[] intKeys, long[] longKeys) {
		String desc = kind.equals("I") ? "(I)I" : kind.equals("J") ? "(J)J" : kind.equals("F") ? "(I)F" : "(J)D";
		MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, name, desc, null, null);
		InsnList il = m.instructions;
		boolean wide = kind.equals("J") || kind.equals("D");
		int slots = 2 + RND.nextInt(3);
		int current = 0;
		for (int i = 0; i < ops.length; i++) {
			int next = RND.nextInt(slots);
			if (wide) {
				il.add(new VarInsnNode(Opcodes.LLOAD, current));
				il.add(new LdcInsnNode(Long.valueOf(longKeys[i])));
				il.add(new InsnNode(ops[i] == 0 ? Opcodes.LXOR : Opcodes.LADD));
				il.add(new VarInsnNode(Opcodes.LSTORE, next));
			} else {
				il.add(new VarInsnNode(Opcodes.ILOAD, current));
				il.add(new LdcInsnNode(Integer.valueOf(intKeys[i])));
				il.add(new InsnNode(ops[i] == 0 ? Opcodes.IXOR : Opcodes.IADD));
				il.add(new VarInsnNode(Opcodes.ISTORE, next));
			}
			junkNumber(il, wide);
			current = next;
		}
		if (wide)
			il.add(new VarInsnNode(Opcodes.LLOAD, current));
		else
			il.add(new VarInsnNode(Opcodes.ILOAD, current));
		if (kind.equals("F"))
			il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "java/lang/Float", "intBitsToFloat", "(I)F", false));
		else if (kind.equals("D"))
			il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "java/lang/Double", "longBitsToDouble", "(J)D", false));
		il.add(new InsnNode(kind.equals("I") ? Opcodes.IRETURN : kind.equals("J") ? Opcodes.LRETURN : kind.equals("F") ? Opcodes.FRETURN : Opcodes.DRETURN));
		return m;
	}

	private static void junkNumber(InsnList il, boolean wide) {
		int times = RND.nextInt(3);
		for (int i = 0; i < times; i++) {
			if (wide) {
				il.add(new LdcInsnNode(Long.valueOf(RND.nextLong())));
				il.add(new LdcInsnNode(Long.valueOf(RND.nextLong())));
				il.add(new InsnNode(RND.nextBoolean() ? Opcodes.LXOR : Opcodes.LADD));
				il.add(new InsnNode(Opcodes.POP2));
			} else {
				il.add(new LdcInsnNode(Integer.valueOf(RND.nextInt())));
				il.add(new LdcInsnNode(Integer.valueOf(RND.nextInt())));
				il.add(new InsnNode(RND.nextBoolean() ? Opcodes.IXOR : Opcodes.IADD));
				il.add(new InsnNode(Opcodes.POP));
			}
		}
	}

	private static AbstractInsnNode intConst(int value) {
		if (value >= -1 && value <= 5)
			return new InsnNode(Opcodes.ICONST_0 + value);
		if (value >= Byte.MIN_VALUE && value <= Byte.MAX_VALUE)
			return new IntInsnNode(Opcodes.BIPUSH, value);
		if (value >= Short.MIN_VALUE && value <= Short.MAX_VALUE)
			return new IntInsnNode(Opcodes.SIPUSH, value);
		return new LdcInsnNode(Integer.valueOf(value));
	}

	private static int freshInt(Random rnd) {
		for (;;) {
			int v = rnd.nextInt();
			if (v != 0 && USED_INT.add(Integer.valueOf(v)))
				return v;
		}
	}

	private static long freshLong(Random rnd) {
		for (;;) {
			long v = rnd.nextLong();
			if (v != 0 && USED_LONG.add(Long.valueOf(v)))
				return v;
		}
	}

	private static int freshCharKey(Random rnd) {
		for (;;) {
			int v = 1 + rnd.nextInt(CHAR_KEY_MAX);
			if (USED_INT.add(Integer.valueOf(v)))
				return v;
		}
	}

	private static String methodName(Random rnd, ClassNode cn, List<MethodNode> pending) {
		outer: for (;;) {
			String s = randomName(rnd);
			for (FieldNode f : cn.fields)
				if (f.name.equals(s))
					continue outer;
			for (MethodNode m : cn.methods)
				if (m.name.equals(s))
					continue outer;
			if (pending != null)
				for (MethodNode m : pending)
					if (m.name.equals(s))
						continue outer;
			return s;
		}
	}

	private static String randomName(Random rnd) {
		StringBuilder sb = new StringBuilder();
		for (int i = 0, n = NAME_MIN + rnd.nextInt(NAME_RANGE); i < n; i++)
			sb.append((char) ('a' + rnd.nextInt(26)));
		return sb.toString();
	}
}
