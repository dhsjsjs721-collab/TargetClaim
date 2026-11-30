import unittest
from rhyme import find,lookup,ru_tail,features,Model,lexicons

class RhymeTests(unittest.TestCase):
    def test_final_devoicing(self):
        self.assertEqual(ru_tail('поро́г'),ru_tail('пото́к'))
        self.assertEqual(ru_tail('любо́вь'),ru_tail('кровь'))
        self.assertNotEqual(ru_tail('бог'),ru_tail('рок'))
    def test_stress(self):
        self.assertNotEqual(ru_tail('за́мок'),ru_tail('замо́к'))
        self.assertEqual(len(lookup('замок')),2)
        self.assertIsNone(ru_tail('абракадабра'))
    def test_strict_not_spelling(self):
        self.assertNotEqual(ru_tail('дым'),ru_tail('грим'))
        self.assertNotEqual(ru_tail('ночь'),ru_tail('мощь'))
        self.assertNotEqual(ru_tail('мир'),ru_tail('мар'))
    def test_ru_output(self):
        r=find('поток',40)
        self.assertIn('клинок',r['ru']['exact'])
        self.assertNotIn('поток',r['ru']['exact'])
        self.assertNotIn('бог',r['ru']['exact'])
        self.assertTrue({'rock','block','clock'} <= {w for w,_ in r['en']['near']})
        self.assertNotIn('night',{w for w,_ in r['en']['near']})
        self.assertEqual(r['ru']['near'],[])
        self.assertEqual(r['en']['exact'],[])
    def test_all_exact_candidates_match(self):
        for w in ('поток','ночь','дым','путь','свет','бит','любовь','рай','за́мок'):
            for cand in find(w,40)['ru']['exact']:
                self.assertTrue(lookup(w)&lookup(cand),(w,cand))
    def test_en_output(self):
        r=find('night',40)
        self.assertIn('light',r['en']['exact'])
        self.assertNotIn('knightmare',r['en']['exact'])
        self.assertNotIn('night',r['en']['exact'])
    def test_model_order(self):
        a=ru_tail('пото́к'); m=Model()
        self.assertGreater(m.score(features(a,ru_tail('клино́к'))),m.score(features(a,ru_tail('ночь'))))
    def test_unknown(self):
        with self.assertRaises(ValueError): find('абракадабра')
    def test_seed_valid(self):
        ru,en,common=lexicons()
        self.assertGreater(len(ru),600)
        self.assertGreater(len(common & en.keys()),800)
        self.assertGreater(len(en),100000)

if __name__=='__main__': unittest.main()
