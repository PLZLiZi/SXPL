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
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

public class Obf {
	public static final int CHAIN = 3;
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
		if (STRINGS)
			obfStrings(cn, own, rnd, generated, counts);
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

	private static void obfStrings(ClassNode cn, Set<String> own, Random rnd, List<MethodNode> generated, int[] counts) {
		List<Object[]> hits = new ArrayList<>();
		for (MethodNode m : cn.methods) {
			if (own.contains(m.name) || m.instructions == null)
				continue;
			for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext())
				if (insn instanceof LdcInsnNode && ((LdcInsnNode) insn).cst instanceof String)
					hits.add(new Object[] { m, insn });
		}
		for (Object[] hit : hits) {
			MethodNode m = (MethodNode) hit[0];
			LdcInsnNode ldc = (LdcInsnNode) hit[1];
			InsnList rep = new InsnList();
			chain(rep, cn, rnd, generated, (String) ldc.cst);
			m.instructions.insert(ldc, rep);
			m.instructions.remove(ldc);
			counts[0]++;
		}
		MethodNode clinit = clinitOf(cn);
		for (FieldNode f : cn.fields) {
			if (!(f.value instanceof String) || readable(f.name))
				continue;
			String plain = (String) f.value;
			f.value = null;
			InsnList set = new InsnList();
			chain(set, cn, rnd, generated, plain);
			set.add(new FieldInsnNode(Opcodes.PUTSTATIC, cn.name, f.name, f.desc));
			clinit.instructions.insert(set);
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
		if (cst instanceof Integer) {
			int plain = ((Integer) cst).intValue();
			int key = freshInt(RND);
			while (!freshCipher(Integer.valueOf(plain ^ key)))
				key = freshInt(RND);
			GEN.add(numberDecryptor(name, "I", key, 0L));
			il.add(new LdcInsnNode(Integer.valueOf(plain ^ key)));
			il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, CN.name, name, "(I)I", false));
		} else if (cst instanceof Long) {
			long plain = ((Long) cst).longValue();
			long key = freshLong(RND);
			while (!freshCipherLong(Long.valueOf(plain ^ key)))
				key = freshLong(RND);
			GEN.add(numberDecryptor(name, "J", 0, key));
			il.add(new LdcInsnNode(Long.valueOf(plain ^ key)));
			il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, CN.name, name, "(J)J", false));
		} else if (cst instanceof Float) {
			int plain = Float.floatToRawIntBits(((Float) cst).floatValue());
			int key = freshInt(RND);
			while (!freshCipher(Integer.valueOf(plain ^ key)))
				key = freshInt(RND);
			GEN.add(numberDecryptor(name, "F", key, 0L));
			il.add(new LdcInsnNode(Integer.valueOf(plain ^ key)));
			il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, CN.name, name, "(I)F", false));
		} else {
			long plain = Double.doubleToRawLongBits(((Double) cst).doubleValue());
			long key = freshLong(RND);
			while (!freshCipherLong(Long.valueOf(plain ^ key)))
				key = freshLong(RND);
			GEN.add(numberDecryptor(name, "D", 0, key));
			il.add(new LdcInsnNode(Long.valueOf(plain ^ key)));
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

	private static void chain(InsnList il, ClassNode cn, Random rnd, List<MethodNode> generated, String plain) {
		int[] kinds = new int[CHAIN];
		int[] keys = new int[CHAIN];
		List<Integer> kindsLeft = new ArrayList<>();
		String enc;
		for (int attempt = 0;; attempt++) {
			kindsLeft.clear();
			for (int i = 0; i < KINDS; i++)
				kindsLeft.add(Integer.valueOf(i));
			enc = plain;
			for (int i = 0; i < CHAIN; i++) {
				kinds[i] = kindsLeft.remove(rnd.nextInt(kindsLeft.size())).intValue();
				keys[i] = freshCharKey(rnd);
				enc = transform(enc, kinds[i], keys[i]);
			}
			if (attempt > TEXT_RETRIES || USED_TEXT.add(enc))
				break;
		}
		String[] names = new String[CHAIN];
		for (int i = CHAIN - 1; i >= 0; i--) {
			int layer = CHAIN - 1 - i;
			names[i] = methodName(rnd, cn, generated);
			generated.add(decryptor(cn.name, names[i], kinds[layer], keys[layer], i + 1 < CHAIN ? names[i + 1] : null));
		}
		il.add(new TypeInsnNode(Opcodes.NEW, "java/lang/String"));
		il.add(new InsnNode(Opcodes.DUP));
		il.add(new LdcInsnNode(enc));
		il.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/String", "toCharArray", "()[C", false));
		il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, cn.name, names[0], "([C)[C", false));
		il.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/String", "<init>", "([C)V", false));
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

	private static MethodNode decryptor(String owner, String name, int kind, int key, String next) {
		MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, name, "([C)[C", null, null);
		Object[] locals = { "[C", Opcodes.INTEGER, Opcodes.INTEGER, Opcodes.INTEGER };
		LabelNode loop = new LabelNode(), end = new LabelNode();
		InsnList il = m.instructions;
		il.add(new VarInsnNode(Opcodes.ALOAD, 0));
		il.add(new InsnNode(Opcodes.ARRAYLENGTH));
		il.add(new VarInsnNode(Opcodes.ISTORE, 1));
		il.add(new InsnNode(Opcodes.ICONST_0));
		il.add(new VarInsnNode(Opcodes.ISTORE, 2));
		il.add(new InsnNode(Opcodes.ICONST_0));
		il.add(new VarInsnNode(Opcodes.ISTORE, 3));
		il.add(loop);
		il.add(new FrameNode(Opcodes.F_NEW, locals.length, locals, 0, new Object[0]));
		il.add(new VarInsnNode(Opcodes.ILOAD, 2));
		if (kind == 0 || kind == 1) {
			il.add(new VarInsnNode(Opcodes.ILOAD, 1));
			il.add(new InsnNode(Opcodes.ICONST_2));
			il.add(new InsnNode(Opcodes.IDIV));
		} else if (kind == 2) {
			il.add(new VarInsnNode(Opcodes.ILOAD, 1));
			il.add(new InsnNode(Opcodes.ICONST_1));
			il.add(new InsnNode(Opcodes.ISUB));
		} else if (kind == 3) {
			il.add(new VarInsnNode(Opcodes.ILOAD, 1));
			il.add(new InsnNode(Opcodes.ICONST_2));
			il.add(new InsnNode(Opcodes.ISUB));
		} else {
			il.add(new VarInsnNode(Opcodes.ILOAD, 1));
		}
		il.add(new JumpInsnNode(Opcodes.IF_ICMPGE, end));
		if (kind <= 3) {
			int step = kind == 0 || kind == 1 ? 1 : kind == 2 ? 2 : 3;
			il.add(new VarInsnNode(Opcodes.ALOAD, 0));
			il.add(new VarInsnNode(Opcodes.ILOAD, 2));
			il.add(new InsnNode(Opcodes.CALOAD));
			il.add(new VarInsnNode(Opcodes.ISTORE, 3));
			il.add(new VarInsnNode(Opcodes.ALOAD, 0));
			il.add(new VarInsnNode(Opcodes.ILOAD, 2));
			il.add(new VarInsnNode(Opcodes.ALOAD, 0));
			if (kind == 0) {
				il.add(new VarInsnNode(Opcodes.ILOAD, 1));
				il.add(new InsnNode(Opcodes.ICONST_1));
				il.add(new InsnNode(Opcodes.ISUB));
				il.add(new VarInsnNode(Opcodes.ILOAD, 2));
				il.add(new InsnNode(Opcodes.ISUB));
			} else if (kind == 1) {
				il.add(new VarInsnNode(Opcodes.ILOAD, 2));
				il.add(new VarInsnNode(Opcodes.ILOAD, 1));
				il.add(new InsnNode(Opcodes.ICONST_2));
				il.add(new InsnNode(Opcodes.IDIV));
				il.add(new InsnNode(Opcodes.IADD));
			} else {
				il.add(new VarInsnNode(Opcodes.ILOAD, 2));
				il.add(intConst(step - 1));
				il.add(new InsnNode(Opcodes.IADD));
			}
			il.add(new InsnNode(Opcodes.CALOAD));
			il.add(new InsnNode(Opcodes.CASTORE));
			il.add(new VarInsnNode(Opcodes.ALOAD, 0));
			if (kind == 0) {
				il.add(new VarInsnNode(Opcodes.ILOAD, 1));
				il.add(new InsnNode(Opcodes.ICONST_1));
				il.add(new InsnNode(Opcodes.ISUB));
				il.add(new VarInsnNode(Opcodes.ILOAD, 2));
				il.add(new InsnNode(Opcodes.ISUB));
			} else if (kind == 1) {
				il.add(new VarInsnNode(Opcodes.ILOAD, 2));
				il.add(new VarInsnNode(Opcodes.ILOAD, 1));
				il.add(new InsnNode(Opcodes.ICONST_2));
				il.add(new InsnNode(Opcodes.IDIV));
				il.add(new InsnNode(Opcodes.IADD));
			} else {
				il.add(new VarInsnNode(Opcodes.ILOAD, 2));
				il.add(intConst(step - 1));
				il.add(new InsnNode(Opcodes.IADD));
			}
			il.add(new VarInsnNode(Opcodes.ILOAD, 3));
			il.add(new InsnNode(Opcodes.CASTORE));
			il.add(new IincInsnNode(2, step));
		} else {
			il.add(new VarInsnNode(Opcodes.ALOAD, 0));
			il.add(new VarInsnNode(Opcodes.ILOAD, 2));
			il.add(new VarInsnNode(Opcodes.ALOAD, 0));
			il.add(new VarInsnNode(Opcodes.ILOAD, 2));
			il.add(new InsnNode(Opcodes.CALOAD));
			switch (kind) {
				case 4:
					il.add(intConst(key & 0xFFFF));
					il.add(new InsnNode(Opcodes.IXOR));
					break;
				case 5:
					il.add(intConst(key & 0xFFFF));
					il.add(new VarInsnNode(Opcodes.ILOAD, 2));
					il.add(new InsnNode(Opcodes.IADD));
					il.add(new InsnNode(Opcodes.IXOR));
					break;
				case 6:
					il.add(intConst(key & 0xFFFF));
					il.add(new VarInsnNode(Opcodes.ILOAD, 2));
					il.add(new InsnNode(Opcodes.ICONST_1));
					il.add(new InsnNode(Opcodes.IADD));
					il.add(new InsnNode(Opcodes.IMUL));
					il.add(new InsnNode(Opcodes.IXOR));
					break;
				case 7:
					il.add(new InsnNode(Opcodes.ICONST_M1));
					il.add(new InsnNode(Opcodes.IXOR));
					break;
				case 8:
					il.add(intConst(key & 0xFFFF));
					il.add(new VarInsnNode(Opcodes.ILOAD, 1));
					il.add(new InsnNode(Opcodes.IADD));
					il.add(new InsnNode(Opcodes.IXOR));
					break;
				default:
					il.add(intConst(key & 0xFFFF));
					il.add(new VarInsnNode(Opcodes.ILOAD, 2));
					il.add(new InsnNode(Opcodes.IXOR));
					il.add(new InsnNode(Opcodes.IXOR));
					break;
			}
			il.add(new InsnNode(Opcodes.I2C));
			il.add(new InsnNode(Opcodes.CASTORE));
			il.add(new IincInsnNode(2, 1));
		}
		il.add(new JumpInsnNode(Opcodes.GOTO, loop));
		il.add(end);
		il.add(new FrameNode(Opcodes.F_NEW, locals.length, locals, 0, new Object[0]));
		il.add(new VarInsnNode(Opcodes.ALOAD, 0));
		if (next != null)
			il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, owner, next, "([C)[C", false));
		il.add(new InsnNode(Opcodes.ARETURN));
		return m;
	}

	private static MethodNode numberDecryptor(String name, String kind, int intKey, long longKey) {
		String desc = kind.equals("I") ? "(I)I" : kind.equals("J") ? "(J)J" : kind.equals("F") ? "(I)F" : "(J)D";
		MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, name, desc, null, null);
		InsnList il = m.instructions;
		if (kind.equals("I")) {
			il.add(new VarInsnNode(Opcodes.ILOAD, 0));
			il.add(new LdcInsnNode(Integer.valueOf(intKey)));
			il.add(new InsnNode(Opcodes.IXOR));
			il.add(new InsnNode(Opcodes.IRETURN));
		} else if (kind.equals("J")) {
			il.add(new VarInsnNode(Opcodes.LLOAD, 0));
			il.add(new LdcInsnNode(Long.valueOf(longKey)));
			il.add(new InsnNode(Opcodes.LXOR));
			il.add(new InsnNode(Opcodes.LRETURN));
		} else if (kind.equals("F")) {
			il.add(new VarInsnNode(Opcodes.ILOAD, 0));
			il.add(new LdcInsnNode(Integer.valueOf(intKey)));
			il.add(new InsnNode(Opcodes.IXOR));
			il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "java/lang/Float", "intBitsToFloat", "(I)F", false));
			il.add(new InsnNode(Opcodes.FRETURN));
		} else {
			il.add(new VarInsnNode(Opcodes.LLOAD, 0));
			il.add(new LdcInsnNode(Long.valueOf(longKey)));
			il.add(new InsnNode(Opcodes.LXOR));
			il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "java/lang/Double", "longBitsToDouble", "(J)D", false));
			il.add(new InsnNode(Opcodes.DRETURN));
		}
		return m;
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

	private static boolean freshCipher(Integer value) {
		return value.intValue() != 0 && USED_INT.add(value);
	}

	private static boolean freshCipherLong(Long value) {
		return value.longValue() != 0L && USED_LONG.add(value);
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
